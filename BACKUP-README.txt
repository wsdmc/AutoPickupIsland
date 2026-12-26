AutoPickupIsland source backup 鈥?version 0.11.7 / 29

Contains all five Gradle modules, shared sources, assets, Gradle wrapper,
top-level diagnostic documentation/test sources/scripts, and the exact original
ColorOS framework required by the build. Project source files are unchanged.

Restore/build (from AutoPickupIsland):
1. Install JDK 17 and Android SDK (compile SDK 36).
2. Set ANDROID_HOME or create your own local.properties with sdk.dir.
3. Run on Windows:
   .\gradlew.bat :app:assembleDebug -PcolorOsFrameworkJar=backup-dependencies/oplus-framework.jar
   For the test application: .\gradlew.bat :testapp:assembleDebug
4. Gradle/Maven dependencies require network access on a fresh machine.
   Diagnostic scripts may contain original machine-specific paths; adjust before use.

The framework JAR is packaged into the resulting module APK as an asset.
End users do not need to install/copy it separately on their phones.

Excluded: build outputs/caches, IDE state, local.properties, device logs/dumps,
screenshots, installed APK backups, and large reverse-engineering work directories.
This is a source backup, not an offline toolchain, signing-key backup, or firmware backup.
OEM binaries are included for the owner's private backup; no redistribution rights are implied.

SHA256SUMS.txt covers every original file included in this archive.