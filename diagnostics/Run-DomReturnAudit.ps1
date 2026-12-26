param([string] $Adb = 'C:\adb-fastboot\adb.exe', [string] $Serial = '3B1F4UE5MS13HQRR')
$ErrorActionPreference = 'Stop'
# Only our synthetic secure page. Uses diagnostic DEX from Build-IsolatedAudit;
# does not clear state, buy/confirm orders, publish cards, or upload page content.
$package = 'io.github.mio.autopickupfixture'
$uidLine = (& $Adb -s $Serial shell cmd package list packages -U $package) -join ''
if ($uidLine -notmatch 'uid:(\d+)') { throw 'Fixture UID missing' }
$fixtureUid = $Matches[1]
& $Adb -s $Serial shell am force-stop $package | Out-Host
& $Adb -s $Serial shell am start -W -n "$package/.NativeFactoryDomActivity" | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Fixture launch failed' }
Start-Sleep -Milliseconds 800
for ($attempt = 0; $attempt -le 10; $attempt++) {
    if ($attempt -gt 0) {
        & $Adb -s $Serial shell input keyevent KEYCODE_HOME
        & $Adb -s $Serial shell am start -W --activity-reorder-to-front -n "$package/.NativeFactoryDomActivity" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Fixture resume failed' }
    }
    $top = (& $Adb -s $Serial shell dumpsys activity activities) -join "`n"
    if ($top -notmatch 'topResumedActivity=[^\r\n]*io\.github\.mio\.autopickupfixture/\.NativeFactoryDomActivity') {
        throw 'Fixture lost foreground; stop without targeting another app'
    }
    $command = "CLASSPATH=/data/local/tmp/mio-pcr-audit.dex:/data/local/tmp/mio-module-audit.apk app_process /system/bin io.github.mio.autopickupisland.UiAgentDomProbe $fixtureUid native_happy original"
    $result = & $Adb -s $Serial shell su -c $command
    $exitCode = $LASTEXITCODE
    $result | Out-Host
    if ($exitCode -ne 0 -or ($result -join '') -notmatch 'PASS UIAgent DOM native_happy.*stage=DONE') {
        throw "Original reader failed on return $attempt"
    }
}
$stock = & $Adb -s $Serial shell su -c "CLASSPATH=/data/local/tmp/mio-pcr-audit.dex:/data/local/tmp/mio-module-audit.apk app_process /system/bin io.github.mio.autopickupisland.UiAgentDomProbe $fixtureUid native_stock"
$stock | Out-Host
if ($LASTEXITCODE -ne 0 -or ($stock -join '') -notmatch 'PASS UIAgent DOM native_stock') { throw 'Stock delegation changed' }
Write-Output 'PASS cold + 10 resume cycles, stock secure denial retained; NOT real payment acceptance.'
