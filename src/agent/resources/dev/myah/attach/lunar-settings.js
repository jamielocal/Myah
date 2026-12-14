(async () => {
    const { ipcMain, BrowserWindow } = process.mainModule.require('electron');
    const fs = process.mainModule.require('node:fs');
    const windows = BrowserWindow.getAllWindows();
    const window = windows[0] || new BrowserWindow({ show: false });
    const event = { sender: window.webContents };
    const state = () => {
        const listener = ipcMain.listeners('electron-redux.INIT_STATE')[0];
        if (!listener) throw Error('Lunar settings are not ready');
        listener(event);
        return JSON.parse(event.returnValue);
    };
    const call = async (name, value) => {
        const handler = ipcMain._invokeHandlers.get('profiles:' + name);
        if (!handler) throw Error('Lunar profile API is unavailable');
        await handler(event, value);
    };
    const initial = state();
    const profiles = initial.profiles.profiles.filter(p =>
        p.gameVersion === '1.8.9' && p.useLunarFeatures && p.lunar?.module !== 'badlion');
    if (!profiles.length) throw Error('No Lunar 1.8.9 profile');
    const argument = '-javaagent:' + __MYAH_AGENT__;
    const merge = value => {
        const old = String(value || '').replace(/(?:"-javaagent:[^"]*[\\/]myah-(?:launcher|runtime-agent)\.jar"|-javaagent:[^\s"]*[\\/]myah-(?:launcher|runtime-agent)\.jar)(?=\s|$)/g, '').trim();
        return (old ? old + ' ' : '') + '"' + argument + '"';
    };
    const changes = profiles.map(p => ({
        id: p.id,
        before: p.overrides?.jvmArguments,
        after: merge(p.overrides?.jvmArguments ?? initial.settings.options['jvm-args'])
    }));
    if (__MYAH_VERIFY__) {
        if (!changes.every(c => c.before === c.after)) throw Error('Lunar did not persist the startup argument');
        return { profiles: changes.length, verified: true };
    }
    fs.writeFileSync(__MYAH_BACKUP__, JSON.stringify({ selected: initial.launch.selectedProfileId, profiles: changes.map(c => ({ id: c.id, jvmArguments: c.before })) }), { flag: 'wx', mode: 0o600 });
    const applied = [];
    try {
        for (const change of changes) {
            await call('select', { id: change.id });
            applied.push(change);
            await call('setJvmArguments', change.after);
            const actual = state().profiles.profiles.find(p => p.id === change.id)?.overrides?.jvmArguments;
            if (actual !== change.after) throw Error('Lunar rejected the startup argument');
        }
    } catch (failure) {
        for (const change of applied.reverse()) {
            await call('select', { id: change.id });
            await call('setJvmArguments', change.before);
        }
        throw failure;
    } finally {
        if (initial.launch.selectedProfileId) await call('select', { id: initial.launch.selectedProfileId });
    }
    return { profiles: changes.length, verified: true };
})()
