param(
    [string] $JavaRoot = 'C:\Program Files\Java\jdk-17',
    [string] $SdkRoot = 'C:\Users\a1510\AppData\Local\Android\Sdk'
)
$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$androidJar = Join-Path $SdkRoot 'platforms\android-36\android.jar'
$moduleClasses = Join-Path $projectRoot 'app\build\intermediates\javac\debug\compileDebugJavaWithJavac\classes'
$moduleApk = Join-Path $projectRoot 'app\build\outputs\apk\debug\app-debug.apk'
$resourceJar = Join-Path $projectRoot 'app\build\intermediates\compile_and_runtime_r_class_jar\debug\processDebugResources\R.jar'
foreach ($required in @($androidJar, $moduleClasses, $moduleApk, $resourceJar)) {
    if (-not (Test-Path -LiteralPath $required)) { throw "Build :app:assembleDebug first; missing $required" }
}
# Fresh generated-output directory: never package diagnostics/classes, which may
# contain stale implicitly compiled production classes from earlier manual tests.
$auditStage = Join-Path $PSScriptRoot ('audit-build\' + [Guid]::NewGuid().ToString('N'))
$classesPath = Join-Path $auditStage 'classes'
$dexPath = Join-Path $auditStage 'dex'
$jarPath = Join-Path $auditStage 'isolated-audit.jar'
$compileClasspathJar = Join-Path $auditStage 'production-compile-classpath.jar'
New-Item -ItemType Directory -Path $classesPath, $dexPath | Out-Null
$testNames = @('LifecycleRegression', 'ColorOsPcrAudit', 'CardLedgerRegression', 'OriginalH5Audit', 'RecognitionPolicyAudit', 'WebProtocolAudit', 'UiAgentDomProbe', 'WechatOriginalDomProbe', 'PageSignalAudit', 'CloudSyncAudit', 'RusTransportAudit', 'RusTransportProbe', 'NativeExtractorAudit', 'NativeAssistProbe', 'OriginalNativeTriggerAudit')
$testNames += @('UiAgentNativeProbe', 'NativeProtocolAudit', 'NativeMerchantRuleAudit')
$testNames += @('OriginalCloudTextProbe', 'CloudNameNotificationAudit')
$sourceFiles = $testNames | ForEach-Object { Join-Path $PSScriptRoot ($_.ToString() + '.java') }
& (Join-Path $JavaRoot 'bin\javac.exe') -encoding UTF8 -implicit:none -cp "$androidJar;$moduleClasses;$resourceJar" -d $classesPath @sourceFiles
if ($LASTEXITCODE -ne 0) { throw "Audit javac failed: $LASTEXITCODE" }
& (Join-Path $JavaRoot 'bin\jar.exe') cf $jarPath -C $classesPath .
if ($LASTEXITCODE -ne 0) { throw "Audit jar failed: $LASTEXITCODE" }
$jarEntries = & (Join-Path $JavaRoot 'bin\jar.exe') tf $jarPath
$allowedClasses = '^io/github/mio/autopickupisland/(' + ($testNames -join '|') + ')(\$[^/]*)?\.class$'
foreach ($entry in $jarEntries) {
    if ($entry.EndsWith('.class') -and $entry -notmatch $allowedClasses) {
        throw "Unexpected class in diagnostic archive: $entry"
    }
}
$env:JAVA_HOME = $JavaRoot
# Resolution only: NEVER pass production classes as D8 program inputs. This
# avoids unresolved shared-interface desugaring while preserving the whitelist.
& (Join-Path $JavaRoot 'bin\jar.exe') cf $compileClasspathJar -C $moduleClasses .
if ($LASTEXITCODE -ne 0) { throw "Audit compile classpath jar failed: $LASTEXITCODE" }
& (Join-Path $SdkRoot 'build-tools\36.0.0\d8.bat') --lib $androidJar --classpath $compileClasspathJar --classpath $resourceJar --output $dexPath $jarPath
if ($LASTEXITCODE -ne 0) { throw "Audit D8 failed: $LASTEXITCODE" }
[pscustomobject]@{
    AuditDex = Join-Path $dexPath 'classes.dex'
    AuditJar = $jarPath
    ModuleApk = $moduleApk
    ModuleSha256 = (Get-FileHash -LiteralPath $moduleApk -Algorithm SHA256).Hash
    ProductionClassesEmbedded = $false
}
