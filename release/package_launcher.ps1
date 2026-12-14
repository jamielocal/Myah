param(
    [Parameter(Mandatory=$true)][string]$JdkHome,
    [Parameter(Mandatory=$true)][string]$SigningKey,
    [string]$OpenSsl = 'openssl',
    [string]$ReleaseDirectory = 'build/launcher-release',
    [string]$NativeDirectory = 'build/native-loader-261204-ui',
    [string]$OutputDirectory = 'build/myah-launcher'
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
$releaseRoot = Join-Path $repoRoot $ReleaseDirectory
$launcherJars = @(Get-ChildItem -LiteralPath $releaseRoot -Filter 'myah-launcher-*.jar')
$modJars = @(Get-ChildItem -LiteralPath $releaseRoot -Filter 'myah-1.8.9-*.jar' | Where-Object { $_.Name -notlike '*-sources.jar' })
$lunarJars = @(Get-ChildItem -LiteralPath $releaseRoot -Filter 'myah-lunar-1.8.9-*.jar' | Where-Object { $_.Name -notlike '*-sources.jar' })
$badlionJars = @(Get-ChildItem -LiteralPath $releaseRoot -Filter 'myah-badlion-1.8.9-*.jar' | Where-Object { $_.Name -notlike '*-sources.jar' })
$agentJars = @(Get-ChildItem -LiteralPath $releaseRoot -Filter 'myah-runtime-agent-*.jar')
if ($launcherJars.Count -ne 1 -or $modJars.Count -ne 1 -or $lunarJars.Count -ne 1 -or $badlionJars.Count -ne 1 -or $agentJars.Count -ne 1) {
    throw 'Build one release with gradlew.bat test build -PmyahOutputDir=build/launcher-release first.'
}
$nativeRoot = Join-Path $repoRoot $NativeDirectory
foreach ($nativeFile in @('myah-native-loader.exe', 'myah-native-agent.dll')) {
    if (!(Test-Path -LiteralPath (Join-Path $nativeRoot $nativeFile) -PathType Leaf)) {
        throw "Missing $nativeFile. Build the native loader into -NativeDirectory before packaging."
    }
}
$outputRoot = Join-Path $repoRoot $OutputDirectory
if (Test-Path -LiteralPath (Join-Path $outputRoot 'Myah Launcher')) {
    throw 'The packaged app already exists. Choose a different -OutputDirectory.'
}
$packageInput = Join-Path $outputRoot 'input'
if (Test-Path -LiteralPath $packageInput) { throw 'The staging directory already exists. Choose a fresh -OutputDirectory to avoid mixing releases.' }
New-Item -ItemType Directory -Force -Path $packageInput | Out-Null
Copy-Item -LiteralPath $launcherJars[0].FullName -Destination (Join-Path $packageInput 'myah-launcher.jar')
Copy-Item -LiteralPath $modJars[0].FullName -Destination $packageInput
Copy-Item -LiteralPath $lunarJars[0].FullName -Destination $packageInput
Copy-Item -LiteralPath $badlionJars[0].FullName -Destination $packageInput
Copy-Item -LiteralPath $agentJars[0].FullName -Destination (Join-Path $packageInput 'myah-runtime-agent.jar')
foreach ($nativeFile in @('myah-native-loader.exe', 'myah-native-agent.dll')) {
    Copy-Item -LiteralPath (Join-Path $nativeRoot $nativeFile) -Destination $packageInput
}
$jpackagePath = Join-Path $JdkHome 'bin/jpackage.exe'
& $jpackagePath --type app-image --name 'Myah Launcher' --app-version 1.0.0 `
    --input $packageInput --dest $outputRoot --main-jar myah-launcher.jar `
    --main-class dev.myah.attach.MyahLauncher `
    --add-modules 'java.desktop,java.net.http,java.sql,jdk.attach,java.instrument,java.logging,java.naming,java.management,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.crypto.mscapi,jdk.unsupported'
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed' }
$lunarShortcut = @('@echo off', '"%~dp0Myah Launcher.exe" --client lunar --runtime %*', 'if errorlevel 1 pause')
[IO.File]::WriteAllLines((Join-Path $outputRoot 'Myah Launcher/Launch Myah in Lunar.cmd'), $lunarShortcut)
$badlionShortcut = @('@echo off', '"%~dp0Myah Launcher.exe" --client badlion %*', 'if errorlevel 1 pause')
[IO.File]::WriteAllLines((Join-Path $outputRoot 'Myah Launcher/Launch Myah in Badlion.cmd'), $badlionShortcut)
$releaseVersion = $modJars[0].BaseName.Substring('myah-1.8.9-'.Length)
$archive = Join-Path $outputRoot 'Myah.Launcher.zip'
& python (Join-Path $PSScriptRoot 'sign_launcher_bundle.py') --directory (Join-Path $outputRoot 'Myah Launcher') `
    --key $SigningKey --version $releaseVersion --openssl $OpenSsl --archive $archive
if ($LASTEXITCODE -ne 0) { throw 'Launcher bundle signing failed' }
& python (Join-Path $PSScriptRoot 'sign_update_manifest.py') --artifact $archive --key $SigningKey `
    --version $releaseVersion --openssl $OpenSsl --url 'https://myah.novoline.lol/v1/update/launcher/download' `
    --output (Join-Path $outputRoot 'launcher.json')
if ($LASTEXITCODE -ne 0) { throw 'Launcher archive signing failed' }
$verification = Start-Process -FilePath (Join-Path $outputRoot 'Myah Launcher/Myah Launcher.exe') `
    -ArgumentList '--verify' -WindowStyle Hidden -Wait -PassThru `
    -RedirectStandardOutput (Join-Path $outputRoot 'verify.out') -RedirectStandardError (Join-Path $outputRoot 'verify.err')
if ($verification.ExitCode -ne 0) { throw 'Packaged launcher verification failed; inspect verify.err' }
Write-Output (Join-Path $outputRoot 'Myah Launcher/Myah Launcher.exe')
