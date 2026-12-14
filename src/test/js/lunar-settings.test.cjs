const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('src/agent/resources/dev/myah/attach/lunar-settings.js', 'utf8');
const agent = 'C:\\Myah folder\\app\\myah-runtime-agent.jar';
function fixture() {
    return { auth: { token: 'never-back-up-auth' }, settings: { options: { 'jvm-args': '-Xmx3G -javaagent:other.jar' } },
        launch: { selectedProfileId: 'modern' }, profiles: { profiles: [
            { id: 'old', gameVersion: '1.8.9', useLunarFeatures: true, lunar: { module: 'lunar' }, overrides: { jvmArguments: '-Dkeep=yes "-javaagent:C:\\old\\myah-launcher.jar"' } },
            { id: 'inherit', gameVersion: '1.8.9', useLunarFeatures: true, lunar: { module: 'optifine' } },
            { id: 'badlion', gameVersion: '1.8.9', useLunarFeatures: true, lunar: { module: 'badlion' } },
            { id: 'modern', gameVersion: '1.21.11', useLunarFeatures: true, lunar: { module: 'fabric' } }
        ] } };
}
async function run(state, verify = false, fail = false) {
    let backup;
    let failed = false;
    const ipcMain = { listeners: () => [event => { event.returnValue = JSON.stringify(state); }], _invokeHandlers: new Map([
        ['profiles:select', async (_, value) => { state.launch.selectedProfileId = value.id; }],
        ['profiles:setJvmArguments', async (_, value) => {
            const p = state.profiles.profiles.find(p => p.id === state.launch.selectedProfileId);
            p.overrides = { ...p.overrides, jvmArguments: value };
            if (fail && !failed && p.id === 'inherit') { failed = true; throw Error('write failed'); }
        }]
    ]) };
    const context = { process: { mainModule: { require: name => name === 'electron'
        ? { ipcMain, BrowserWindow: { getAllWindows: () => [{ webContents: {} }] } }
        : { writeFileSync: (_, body) => { backup = body; } } } } };
    const script = source.replace('__MYAH_AGENT__', JSON.stringify(agent)).replace('__MYAH_BACKUP__', JSON.stringify('backup.json')).replace('__MYAH_VERIFY__', String(verify));
    const result = await vm.runInNewContext(script, context);
    return { result, backup };
}
(async () => {
    const state = fixture();
    const untouched = JSON.stringify(state.profiles.profiles.slice(2));
    const first = await run(state);
    assert.equal(first.result.profiles, 2);
    assert.equal(state.launch.selectedProfileId, 'modern');
    assert.equal(JSON.stringify(state.profiles.profiles.slice(2)), untouched);
    assert(!first.backup.includes('never-back-up-auth'));
    assert(state.profiles.profiles[0].overrides.jvmArguments.startsWith('-Dkeep=yes '));
    assert(!state.profiles.profiles[0].overrides.jvmArguments.includes('C:\\old'));
    assert(state.profiles.profiles[1].overrides.jvmArguments.startsWith('-Xmx3G -javaagent:other.jar '));
    const once = JSON.stringify(state);
    await run(state);
    assert.equal(JSON.stringify(state), once);
    await run(JSON.parse(JSON.stringify(state)), true);
    state.profiles.profiles[0].overrides.jvmArguments = '-Dkeep=yes';
    await assert.rejects(run(state, true), /did not persist/);
    const rollback = fixture();
    const before = JSON.stringify(rollback);
    await assert.rejects(run(rollback, false, true), /write failed/);
    for (const profile of rollback.profiles.profiles) {
        if (profile.overrides && Object.values(profile.overrides).every(value => value === undefined)) delete profile.overrides;
    }
    assert.equal(JSON.stringify(rollback), before);
    console.log('PASS: profile overrides, inherited flags, version filtering, repeat install, persisted verification and rollback');
})().catch(error => { console.error(error); process.exitCode = 1; });
