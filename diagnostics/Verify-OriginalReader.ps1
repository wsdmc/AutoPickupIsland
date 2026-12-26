param(
    [string] $FirmwareJar = 'E:\MIO\ColorOS16\system\system\framework\oplus-framework.jar',
    [string] $JavaRoot = 'C:\Program Files\Java\jdk-17',
    [ValidateSet('testapp', 'collector-carrier')]
    [string] $Module = 'testapp'
)
$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$fixtureApk = Join-Path $projectRoot "$Module\build\outputs\apk\debug\$Module-debug.apk"
$expected = '3B47A02BEC547B3218F8A9FF94E11BB443E985B9B980314A9E0BEDD82DF8AF78'
if ((Get-FileHash -LiteralPath $FirmwareJar -Algorithm SHA256).Hash -cne $expected) {
    throw 'Firmware input does not match the audited original'
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::OpenRead($fixtureApk)
try {
    $entry = $archive.GetEntry('assets/coloros-original/oplus-framework.jar')
    if ($null -eq $entry) { throw 'Missing original reader asset' }
    $stream = $entry.Open()
    $digest = [System.Security.Cryptography.SHA256]::Create()
    try {
        $actual = [BitConverter]::ToString($digest.ComputeHash($stream)).Replace('-', '')
        if ($actual -cne $expected) { throw 'Packaged original framework bytes changed' }
    } finally { $digest.Dispose(); $stream.Dispose() }
    if ($entry.Length -ne (Get-Item -LiteralPath $FirmwareJar).Length) { throw 'Original framework size mismatch' }
} finally { $archive.Dispose() }
$classes = Join-Path $projectRoot "$Module\build\intermediates\javac\debug\compileDebugJavaWithJavac\classes"
$reader = & (Join-Path $JavaRoot 'bin\javap.exe') -classpath $classes -p -c io.github.mio.autopickupisland.coloros.OriginalColorOsWebReader
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect compiled reader adapter' }
foreach ($name in @('WebViewExtractHelper', 'android.util.Reflect', 'findWebViewTraversal', 'findWebViewTraversalReverse',
        'getDocumentHTML', 'getLeafNodes', 'getNodes', 'getPageId', 'getMiniProgramContentByRoute', 'getMiniProgramNodes')) {
    if (($reader -join "`n") -notmatch [regex]::Escape($name)) { throw "Missing original entry: $name" }
}
if (($reader -join "`n") -match 'ColorOsWebProtocol\.') { throw 'Original reader unexpectedly uses rewritten script generation' }
Write-Output "PASS original reader packaging: original JAR byte-identical SHA256=$expected; compiled adapter entry names verified. Static verification only, NOT device execution."
