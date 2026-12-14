param(
    [Parameter(Mandatory=$true)][string]$PackageDirectory,
    [string]$JdkHome = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot'
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
$image = (Resolve-Path -LiteralPath (Join-Path $repoRoot $PackageDirectory)).Path
$jar = Join-Path $image 'app/myah-launcher.jar'
$runtime = Join-Path $image 'runtime'
$smokeRoot = Join-Path $repoRoot ('build/lunar-install-smoke/' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $smokeRoot -Force | Out-Null
# This is a live installer test: it restarts Lunar's launcher and sets the real profile arguments.
$source = @'
package dev.myah.attach;
import java.nio.file.*;
public final class LunarInstallSmoke {
    public static void main(String[] args) throws Exception {
        Path image = Paths.get(args[0]).toAbsolutePath();
        if (!Paths.get(System.getProperty("java.home")).toRealPath().equals(image.resolve("runtime").toRealPath())) {
            throw new AssertionError("Test must use the packaged runtime module image");
        }
        LunarSettingsBridge.checkRuntime();
        Path target = LunarStartupInstall.install(image, Paths.get(System.getenv("LOCALAPPDATA"), "Myah", "loader"),
            Paths.get(System.getProperty("user.home"), ".lunarclient"));
        LauncherIntegrity.verifyDirectory(target);
        System.out.println("PASS: packaged runtime installed Myah and a fresh Lunar process verified the saved arguments");
    }
}
'@
$sourcePath = Join-Path $smokeRoot 'LunarInstallSmoke.java'
[IO.File]::WriteAllText($sourcePath, $source)
& (Join-Path $JdkHome 'bin/javac.exe') -cp $jar -d $smokeRoot $sourcePath
if ($LASTEXITCODE -ne 0) { throw 'Installer test compilation failed' }
# jpackage omits java.exe; use a matching JDK launcher with the packaged module image, not its full JDK.
& (Join-Path $JdkHome 'bin/java.exe') "-Djava.home=$runtime" -cp "$jar;$smokeRoot" dev.myah.attach.LunarInstallSmoke $image
if ($LASTEXITCODE -ne 0) { throw 'Live installer test failed in the packaged runtime' }
