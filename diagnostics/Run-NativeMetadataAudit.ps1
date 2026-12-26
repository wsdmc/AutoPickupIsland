param([string] $Adb = 'C:\adb-fastboot\adb.exe', [string] $Serial = '3B1F4UE5MS13HQRR', [switch] $NativeChain, [switch] $WindowInteraction, [switch] $ShellForeground)
$ErrorActionPreference = 'Stop'
# Requires the matching fixture >=0.3.2 already installed. Does not install APKs,
# reboot, upload or capture merchant pages. Briefly opens only our synthetic
# secure Activity, then closes it. No main-module settings/ledger mutations.
$instrumentArgs = @('shell', 'toybox', 'timeout', '-k', '2', '25', 'am', 'instrument')
$expectedAssertions = '42'
if ($NativeChain) {
    Write-Output 'Native chain test uses ordinary fixture process permissions; no hidden API exemptions.'
    $instrumentArgs += @('-e', 'native_chain', 'true')
    $expectedAssertions = '107'
}
if ($WindowInteraction) {
    $instrumentArgs += @('-e', 'window_interaction', 'true')
    $expectedAssertions = [string]([int]$expectedAssertions + 20)
}
# Xiaomi refuses instrumentation-created activities when the fixture is in the
# background. Normal explicit launch first; do not alter background-start policy.
& $Adb -s $Serial shell am start -W -n io.github.mio.autopickupfixture/.MainActivity | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Cannot open synthetic fixture' }
$instrumentArgs += @('-w', '-e', 'operation', 'native-metadata', 'io.github.mio.autopickupfixture/.NativeMetadataInstrumentation')
$launchJob = $null
try {
    if ($ShellForeground) {
        # Instrumentation restarts the process and OS4 can deny its subsequent
        # background Activity start even after MainActivity was foreground.
        # One explicit shell launch of our own Activity; no permission changes.
        $launchJob = Start-Job -ArgumentList $Adb, $Serial -ScriptBlock {
            param($auditAdb, $auditSerial)
            Start-Sleep -Milliseconds 1200
            & $auditAdb -s $auditSerial shell toybox timeout 5 am start -W -n io.github.mio.autopickupfixture/.NativeMetadataAuditActivity
        }
    }
    $result = & $Adb -s $Serial @instrumentArgs
    $exitCode = $LASTEXITCODE
} finally {
    if ($null -ne $launchJob) {
        $null = Wait-Job $launchJob -Timeout 8
        if ($launchJob.State -eq 'Running') { Stop-Job $launchJob }
        Receive-Job $launchJob | Out-Host
        Remove-Job $launchJob
    }
}
$result | Out-Host
$joined = $result -join "`n"
if ($exitCode -ne 0 -or $joined -notmatch 'completed=true' -or $joined -notmatch "assertions=$expectedAssertions" -or $joined -notmatch 'capabilities=OK:visibility=true:bounds=true') {
    if ($exitCode -eq 124 -or $exitCode -eq 137) {
        & $Adb -s $Serial shell am force-stop io.github.mio.autopickupfixture | Out-Host
    }
    throw 'Native metadata audit failed or capabilities missing; do not claim production parity.'
}
