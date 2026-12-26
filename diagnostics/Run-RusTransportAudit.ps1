param(
    [string] $JavaRoot = 'C:\Program Files\Java\jdk-17',
    [switch] $Query,
    [switch] $FirmwareBaseline
)
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$stage = Join-Path $PSScriptRoot ('rus-transport-audit\' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stage | Out-Null
$cacheRoot = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$jsonJar = @(Get-ChildItem -LiteralPath (Join-Path $cacheRoot 'org.json\json') -Recurse -Filter 'json-*.jar')[0].FullName
if (-not $jsonJar) { throw 'Local JSON test dependency missing' }
$production = Join-Path $project 'app\src\main\java\io\github\mio\autopickupisland\ColorOsRusTransport.java'
$moduleClasses = Join-Path $project 'app\build\intermediates\javac\debug\compileDebugJavaWithJavac\classes'
$androidJar = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platforms\android-36\android.jar'
& (Join-Path $JavaRoot 'bin\javac.exe') -encoding UTF8 -implicit:none -cp "$jsonJar;$androidJar;$moduleClasses" -d $stage $production (Join-Path (Split-Path -Parent $production) 'ColorOsRusManifest.java') (Join-Path $PSScriptRoot 'RusTransportAudit.java') (Join-Path $PSScriptRoot 'RusTransportProbe.java')
if ($LASTEXITCODE -ne 0) { throw 'RUS diagnostic compilation failed' }
& (Join-Path $JavaRoot 'bin\java.exe') -cp "$stage;$jsonJar" io.github.mio.autopickupisland.RusTransportAudit
if ($LASTEXITCODE -ne 0) { throw 'RUS offline contract failed' }
if ($Query) {
    $bcJar = @(Get-ChildItem -LiteralPath (Join-Path $cacheRoot 'org.bouncycastle\bcprov-jdk18on') -Recurse -Filter 'bcprov-*.jar')[0].FullName
    if (-not $bcJar) { throw 'Local desktop crypto provider missing' }
    # One read-only request, production URL fixed in source. Normal JVM proxy policy is unchanged.
    $probeArgs = @('--query')
    if ($FirmwareBaseline) { $probeArgs += '--firmware-baseline' }
    & (Join-Path $JavaRoot 'bin\java.exe') -cp "$stage;$jsonJar;$bcJar" io.github.mio.autopickupisland.RusTransportProbe @probeArgs
    if ($LASTEXITCODE -ne 0) { Write-Warning 'RUS query did not obtain usable rules; nothing installed.' }
}
