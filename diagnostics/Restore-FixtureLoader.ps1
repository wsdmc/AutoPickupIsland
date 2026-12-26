param(
    [string] $Serial = '3B1F4UE5MS13HQRR',
    [string] $AdbPath = 'C:\adb-fastboot\adb.exe',
    [switch] $IncludeWechat
)
$ErrorActionPreference = 'Stop'
function Invoke-FixtureRollback([string[]] $Arguments) {
    & $AdbPath -s $Serial @Arguments
    if ($LASTEXITCODE -ne 0) { throw ('Fixture rollback failed: ' + $Arguments[0]) }
}
# Only the experiment's explicit flag is moved. Never restore/overwrite the live
# LSPosed DB or change the production module / another module's scope.
Invoke-FixtureRollback @('get-state')
Invoke-FixtureRollback @('shell', 'su', '-c', 'test', '-d', '/data/system')
& $AdbPath -s $Serial shell su -c test -e /data/system/mio-fixture-loader.enable
$flagCheck = $LASTEXITCODE
if ($flagCheck -eq 0) {
    # Preserve earlier rollback markers too. A fixed .disabled name would make
    # mv -n silently keep the enable flag on a second experiment.
    $disabledMarker = '/data/system/mio-fixture-loader.disabled.' + [Guid]::NewGuid().ToString('N')
    Invoke-FixtureRollback @('shell', 'su', '-c', 'test', '!', '-e', $disabledMarker)
    Invoke-FixtureRollback @('shell', 'su', '-c', 'mv', '-n', '/data/system/mio-fixture-loader.enable', $disabledMarker)
} elseif ($flagCheck -ne 1) {
    throw 'Cannot establish fixture enable flag state'
}
# One command per ADB invocation: nested conditional shell quoting is not
# reliable across Windows PowerShell, adb shell and su -c.
Invoke-FixtureRollback @('shell', 'su', '-c', 'test', '!', '-e', '/data/system/mio-fixture-loader.enable')
& $AdbPath -s $Serial shell su -c test -e /data/system/mio-wechat-loader.enable
$wechatCheck = $LASTEXITCODE
if ($wechatCheck -notin @(0, 1)) { throw 'Cannot establish WeChat enable flag state' }
if ($IncludeWechat -and $wechatCheck -eq 0) {
    $wechatDisabled = '/data/system/mio-wechat-loader.disabled.' + [Guid]::NewGuid().ToString('N')
    Invoke-FixtureRollback @('shell', 'su', '-c', 'test', '!', '-e', $wechatDisabled)
    Invoke-FixtureRollback @('shell', 'su', '-c', 'mv', '-n', '/data/system/mio-wechat-loader.enable', $wechatDisabled)
    Invoke-FixtureRollback @('shell', 'su', '-c', 'test', '!', '-e', '/data/system/mio-wechat-loader.enable')
    $wechatCheck = 1
}
if ($wechatCheck -eq 1) {
    Invoke-FixtureRollback @('shell', 'su', '-c', '/data/adb/lspd/cli modules disable --json io.github.mio.fixtureloader')
} else {
    Write-Output 'WeChat gate remains active; shared loader enable state was preserved.'
}
Invoke-FixtureRollback @('shell', 'am', 'force-stop', 'io.github.mio.autopickupfixture')
if ($IncludeWechat) {
    Invoke-FixtureRollback @('shell', 'am', 'force-stop', 'com.tencent.mm')
    Write-Output 'WeChat reader gate removed and WeChat stopped to discard the cached carrier. No chat data was removed.'
}
Write-Output 'Fixture gate absent and fixture stopped. No reboot, scope changes or main module changes. Moved markers are recoverable.'
