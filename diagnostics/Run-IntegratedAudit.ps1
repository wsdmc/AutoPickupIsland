param([string] $JavaRoot = 'C:\Program Files\Java\jdk-17')
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$stage = Join-Path $PSScriptRoot ('integrated-audit\' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stage | Out-Null
$production = Join-Path $project 'app\build\intermediates\javac\debug\compileDebugJavaWithJavac\classes'
& (Join-Path $JavaRoot 'bin\javac.exe') -encoding UTF8 -implicit:none -cp $production -d $stage (Join-Path $PSScriptRoot 'IntegratedLoaderAudit.java') (Join-Path $PSScriptRoot 'IntegratedPackageAudit.java')
if ($LASTEXITCODE -ne 0) { throw 'Audit compilation failed' }
& (Join-Path $JavaRoot 'bin\java.exe') -cp "$stage;$production" io.github.mio.autopickupisland.IntegratedLoaderAudit
if ($LASTEXITCODE -ne 0) { throw 'Loader boundaries failed' }
& (Join-Path $JavaRoot 'bin\java.exe') -cp $stage io.github.mio.autopickupisland.IntegratedPackageAudit (Join-Path $project 'app\build\outputs\apk\debug\app-debug.apk')
if ($LASTEXITCODE -ne 0) { throw 'Integrated APK packaging failed' }
