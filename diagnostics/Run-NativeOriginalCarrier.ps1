param(
    [string] $Serial = '3B1F4UE5MS13HQRR',
    [string] $AdbPath = 'C:\adb-fastboot\adb.exe'
)
$ErrorActionPreference = 'Stop'
# Explicit DEVICE EXPERIMENT: the already-loaded isolated fixture hook must exist.
# No persistent module enable, reboot, production install/scope edit or real page.
# Build/push isolated diagnostics and install matching testapp/carrier BEFORE use.
function Invoke-NativeAdb([string[]] $Arguments) {
    $result = & $AdbPath -s $Serial @Arguments
    if ($LASTEXITCODE -ne 0) { throw ('Native fixture operation failed: ' + $Arguments[0]) }
    return $result
}
function Assert-FixtureForeground {
    $state = Invoke-NativeAdb @('shell', 'dumpsys', 'activity', 'activities')
    if ((($state | Select-String 'topResumedActivity=') -join '') -notmatch 'io.github.mio.autopickupfixture/.NativeFactoryDomActivity') {
        throw 'Native fixture is not foreground; refusing capture'
    }
}
function Start-Fixture([bool] $Wrapper) {
    Invoke-NativeAdb @('shell', 'am', 'force-stop', 'io.github.mio.autopickupfixture') | Out-Host
    Invoke-NativeAdb @('shell', 'am', 'start', '-W', '-n', 'io.github.mio.autopickupfixture/.NativeFactoryDomActivity',
        '--ez', 'configured_wrapper', $Wrapper.ToString().ToLowerInvariant()) | Out-Host
    Assert-FixtureForeground
}
function Invoke-NativeProbe([string] $Case) {
    Assert-FixtureForeground
    $result = Invoke-NativeAdb @('shell', 'su', '-c',
        "CLASSPATH=/data/local/tmp/mio-pcr-audit.dex:/data/local/tmp/mio-module-audit.apk app_process /system/bin io.github.mio.autopickupisland.UiAgentDomProbe 10483 native_$Case original")
    $result | Out-Host
    if (($result -join "`n") -notmatch "(?m)^PASS UIAgent DOM native_$Case;") { throw 'Missing probe success' }
}
function Fixture-Maps {
    $fixturePid = ((Invoke-NativeAdb @('shell', 'pidof', 'io.github.mio.autopickupfixture')) -join '').Trim()
    if ($fixturePid -notmatch '^[0-9]+$') { throw 'Fixture PID missing or ambiguous' }
    return ((Invoke-NativeAdb @('shell', 'su', '-c', "cat /proc/$fixturePid/maps")) -join "`n")
}
Invoke-NativeAdb @('get-state') | Out-Host
$beforePids = ((Invoke-NativeAdb @('shell', 'pidof', 'system_server', 'com.android.systemui')) -join '').Trim()
if ($beforePids -notmatch '^\d+ \d+$') { throw 'System PID baseline missing' }
try {
    Invoke-NativeAdb @('shell', 'su', '-c', 'test', '!', '-e', '/data/system/mio-fixture-loader.enable') | Out-Host
    Start-Fixture $false
    Invoke-NativeProbe 'stock'
    if ((Fixture-Maps) -match 'collectorcarrier|coloros-reader-') { throw 'Baseline unexpectedly contains experimental code' }
    Invoke-NativeAdb @('shell', 'su', '-c', 'touch', '/data/system/mio-fixture-loader.enable') | Out-Host
    Invoke-NativeAdb @('shell', 'su', '-c', 'chmod', '600', '/data/system/mio-fixture-loader.enable') | Out-Host
    Start-Fixture $false
    Invoke-NativeProbe 'stock'
    $maps = Fixture-Maps
    if ($maps -notmatch 'collectorcarrier' -or $maps -match 'coloros-reader-') { throw 'Lazy-load boundary failed' }
    Write-Output 'PASS stock request uses carrier delegate WITHOUT loading original framework JAR'
    foreach ($case in @('expired', 'navigation', 'activity', 'selection_type', 'class_limit', 'method_limit')) { Invoke-NativeProbe $case }
    if ((Fixture-Maps) -match 'coloros-reader-') { throw 'Rejected request caused original-code loading' }
    Invoke-NativeProbe 'happy'
    Invoke-NativeProbe 'nonce'
    $originalHash = '3b47a02bec547b3218f8a9ff94e11bb443e985b9b980314a9e0bedd82df8af78'
    if ((Fixture-Maps) -notmatch "coloros-reader-$originalHash") { throw 'Original reader JAR mapping missing' }
    Write-Output 'PASS ordinary Activity maps verified original ColorOS reader JAR after first valid read'
    Start-Fixture $true
    Invoke-NativeProbe 'missing_class'
    Invoke-NativeProbe 'configured'
    Invoke-NativeProbe 'stock'
    $afterPids = ((Invoke-NativeAdb @('shell', 'pidof', 'system_server', 'com.android.systemui')) -join '').Trim()
    if ($afterPids -ne $beforePids) { throw 'System process PID changed during fixture experiment' }
    Write-Output "PASS original carrier + XML selection; system PIDs unchanged: $afterPids"
} finally {
    & (Join-Path $PSScriptRoot 'Restore-FixtureLoader.ps1') -Serial $Serial -AdbPath $AdbPath
}
try {
    Start-Fixture $false
    Invoke-NativeProbe 'stock'
    $maps = Fixture-Maps
    if ($maps -match 'collectorcarrier|coloros-reader-' -or $maps -notmatch 'ContentCatcherOS4') { throw 'Cold rollback map check failed' }
    Write-Output 'PASS cold rollback to stock ContentCatcher; no carrier/original reader mapped'
} finally {
    Invoke-NativeAdb @('shell', 'am', 'force-stop', 'io.github.mio.autopickupfixture') | Out-Host
}
