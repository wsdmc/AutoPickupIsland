param([string] $Adb = 'C:\adb-fastboot\adb.exe', [string] $Serial = '3B1F4UE5MS13HQRR', [switch] $SelfRegistered)
$ErrorActionPreference = 'Stop'
# Explicit foreground fixture only. No merchant capture or notification publishing.
$artifact = & (Join-Path $PSScriptRoot 'Build-IsolatedAudit.ps1')
& $Adb -s $Serial push $artifact.AuditDex /data/local/tmp/mio-pcr-audit.dex | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Diagnostic push failed' }
& $Adb -s $Serial push $artifact.ModuleApk /data/local/tmp/mio-module-audit.apk | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Module audit push failed' }
$fixturePackage = 'io.github.mio.autopickupfixture'
$uidLine = (& $Adb -s $Serial shell cmd package list packages -U $fixturePackage) -join ''
if ($uidLine -notmatch 'uid:(\d+)') { throw 'Fixture UID missing' }
$fixtureUid = $Matches[1]
& $Adb -s $Serial shell am force-stop $fixturePackage | Out-Host
$launch = @('shell', 'am', 'start', '-W', '-n', "$fixturePackage/.NativeTransportFixtureActivity")
if ($SelfRegistered) { $launch += @('--ez', 'self_register', 'true') }
& $Adb -s $Serial @launch | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Fixture launch failed' }
$tasks = (& $Adb -s $Serial shell dumpsys activity activities) -join "`n"
if ($tasks -notmatch 'topResumedActivity=[^\r\n]*io\.github\.mio\.autopickupfixture/\.NativeTransportFixtureActivity t(\d+)') {
    throw 'Native fixture not foreground; do not target another task'
}
$fixtureTask = $Matches[1]
$command = "CLASSPATH=/data/local/tmp/mio-pcr-audit.dex:/data/local/tmp/mio-module-audit.apk app_process /system/bin io.github.mio.autopickupisland.UiAgentNativeProbe $fixtureUid $fixtureTask"
$report = & $Adb -s $Serial shell su -c $command
$report | Out-Host
if ($LASTEXITCODE -ne 0 -or ($report -join '') -notmatch '^PASS native UIAgent') { throw 'Native transport failed' }
Write-Output "Transport passed; fixture self registration=$SelfRegistered. Not merchant/notification acceptance."
