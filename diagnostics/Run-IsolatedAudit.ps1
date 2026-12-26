param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^[A-Za-z0-9._:-]+$')]
    [string] $Serial,
    [string] $AdbPath = 'C:\adb-fastboot\adb.exe',
    [string] $ColorOsRoot = 'E:\MIO\ColorOS16'
)
$ErrorActionPreference = 'Stop'
function Invoke-AuditAdb([string[]] $Arguments) {
    $lines = & $AdbPath -s $Serial @Arguments
    if ($LASTEXITCODE -ne 0) { throw "ADB audit operation failed ($LASTEXITCODE): $($Arguments[0])" }
    return $lines
}
if ((Invoke-AuditAdb @('get-state')) -ne 'device') { throw 'Target device is not online' }
$rootIdentity = Invoke-AuditAdb @('shell', 'su', '-c', 'id')
if (($rootIdentity -join '') -notmatch 'uid=0\(root\)') { throw 'Isolated audit requires root app_process' }
$artifact = & (Join-Path $PSScriptRoot 'Build-IsolatedAudit.ps1')
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$inputs = @(
    @((Join-Path $PSScriptRoot 'rus-sys_aifluid-20260702-verified.xml'), '/data/local/tmp/mio-native-cloud-rules-audit.xml'),
    @($artifact.AuditDex, '/data/local/tmp/mio-pcr-audit.dex'),
    @($artifact.ModuleApk, '/data/local/tmp/mio-module-audit.apk'),
    @((Join-Path $projectRoot 'app\src\main\assets\coloros\pcr_plugin.apk'), '/data/local/tmp/mio-original-pcr-audit.apk'),
    @((Join-Path $ColorOsRoot 'system_ext\priv-app\OplusExSystemService\OplusExSystemService.apk'), '/data/local/tmp/mio-original-exsystem-audit.apk'),
    @((Join-Path $ColorOsRoot 'my_stock\app\Gleaner\Gleaner.apk'), '/data/local/tmp/mio-original-gleaner-audit.apk'),
    @((Join-Path $ColorOsRoot 'system\system\framework\oplus-framework.jar'), '/data/local/tmp/mio-original-oplus-framework-audit.jar')
)
foreach ($pair in $inputs) {
    if (-not (Test-Path -LiteralPath $pair[0] -PathType Leaf)) { throw "Missing audit input: $($pair[0])" }
}
foreach ($pair in $inputs) {
    Invoke-AuditAdb @('push', $pair[0], $pair[1]) | Out-Host
    $expectedHash = (Get-FileHash -LiteralPath $pair[0] -Algorithm SHA256).Hash
    $remoteHash = ((Invoke-AuditAdb @('shell', 'sha256sum', $pair[1])) -join '').Split(' ')[0]
    if ($remoteHash -ine $expectedHash) { throw "Audit SHA256 mismatch: $($pair[1])" }
}
# Diagnostic DEX contains only tests; all production classes come from this exact APK.
# No installation, hooks, foreground sampling, notifications or network requests.
$classPath = 'CLASSPATH=/data/local/tmp/mio-pcr-audit.dex:/data/local/tmp/mio-module-audit.apk'
$testCases = @(
    @('NativeProtocolAudit', '', '26'),
    @('NativeMerchantRuleAudit', '/data/local/tmp/mio-module-audit.apk /data/local/tmp/mio-native-cloud-rules-audit.xml', '230'),
    @('CloudSyncAudit', '', '28'),
    @('RusTransportAudit', '', '40'),
    @('PageSignalAudit', '', '29'),
    @('NativeExtractorAudit', '/data/local/tmp/mio-original-exsystem-audit.apk /data/local/tmp/mio-original-oplus-framework-audit.jar', '[1-9][0-9]*'),
    @('OriginalNativeTriggerAudit', '/data/local/tmp/mio-original-exsystem-audit.apk', '8'),
    @('OriginalH5Audit', '/data/local/tmp/mio-original-gleaner-audit.apk', '26'),
    @('LifecycleRegression', '/data/local/tmp/mio-original-exsystem-audit.apk', '42'),
    @('CardLedgerRegression', '', '55'),
    @('ColorOsPcrAudit', '/data/local/tmp/mio-original-pcr-audit.apk', '94'),
    @('RecognitionPolicyAudit', '/data/local/tmp/mio-original-exsystem-audit.apk', '[1-9][0-9]*'),
    @('WebProtocolAudit', '/data/local/tmp/mio-original-exsystem-audit.apk /data/local/tmp/mio-original-oplus-framework-audit.jar', '[1-9][0-9]*')
)
foreach ($case in $testCases) {
    $remoteCommand = "$classPath app_process /system/bin io.github.mio.autopickupisland.$($case[0]) $($case[1])"
    $result = Invoke-AuditAdb @('shell', 'su', '-c', $remoteCommand)
    $result | Out-Host
    if (($result -join "`n") -notmatch "(?m)^PASS $($case[2]) ") {
        throw "Missing expected assertion summary: $($case[0])"
    }
}
Write-Output "All $($testCases.Count) isolated suites passed; module SHA256=$($artifact.ModuleSha256). Not full-chain acceptance."
