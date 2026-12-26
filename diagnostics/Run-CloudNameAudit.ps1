param([string] $JavaRoot = 'C:\Program Files\Java\jdk-17', [string] $SdkRoot = 'C:\Users\a1510\AppData\Local\Android\Sdk')
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$production = Join-Path $project 'app\build\intermediates\javac\debug\compileDebugJavaWithJavac\classes'
$android = Join-Path $SdkRoot 'platforms\android-36\android.jar'
$stage = Join-Path $PSScriptRoot ('cloud-name-audit\' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stage | Out-Null
& (Join-Path $JavaRoot 'bin\javac.exe') -encoding UTF8 -implicit:none -cp "$production;$android" -d $stage (Join-Path $PSScriptRoot 'CloudNameAudit.java')
if ($LASTEXITCODE -ne 0) { throw 'Cloud-name audit compile failed' }
& (Join-Path $JavaRoot 'bin\java.exe') -cp "$stage;$production;$android" io.github.mio.autopickupisland.CloudNameAudit
if ($LASTEXITCODE -ne 0) { throw 'Cloud-name audit failed' }
