# Honor InstallerBypass

**English** | [简体中文](README.zh-CN.md)

LSPosed module (Modern libxposed API 102) that bypasses all security checks in the Honor system package installer and auto-clicks the install button.

## Features

- **Direct install bypass** — hooks `PackageInstallerActivity.onResume()` and calls `W0(true)` to start installation immediately, skipping every UI gate
- **Security gate override** — forces `x0()` to return `true` (no-detect channel), overrides `HnControlResult` to always allow
- **SafeMode auto-close** — automatically closes SafeMode warning bottom sheets
- **Risk dialog suppression** — suppresses risk tip dialogs and auto-checks the "I understand" checkbox

## Requirements

- Rooted device with **LSPosed 2.2.0+** (libxposed API 102)
- **MagicOS 11** (Honor)
- Target: `com.android.packageinstaller` (Honor system package installer **v14.0.39.307**)

## Installation

1. Download `Honor-InstallerBypass-v1.0.apk` from [Releases](../../releases)
2. Install the APK
3. Open LSPosed Manager → Modules → Enable **Honor InstallerBypass**
4. Scope is auto-set to `com.android.packageinstaller` (staticScope)
5. **Reboot** the device
6. Try installing any APK — security checks are bypassed automatically

## Build

No Gradle. Build chain: `javac → d8 → aapt2 → zipalign → apksigner`

```bash
# Prerequisites: JDK 17, Android SDK (build-tools + platforms), libxposed API 102 AAR

# 1. Get libxposed API 102 classes.jar (compileOnly, NOT bundled in APK)
#    Download from Maven Central: io.github.libxposed:api:102.0.0

# 2. Compile
javac -encoding UTF-8 -source 17 -target 17 \
  -classpath "$ANDROID_JAR:libxposed-api-102.jar" \
  -d build/classes src/com/installerbypass/honor/MainHook.java

# 3. DEX (only your classes, NOT the API)
d8 --release --lib "$ANDROID_JAR" --output build/dex \
  build/classes/com/installerbypass/honor/MainHook.class

# 4. Package
aapt2 compile --dir res -o build/res.zip
aapt2 link -o build/base.apk -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml build/res.zip --auto-add-overlay

# 5. Inject DEX + META-INF/xposed/
#    classes.dex → APK root
#    META-INF/xposed/{java_init.list, module.prop, scope.list} → APK

# 6. Sign
zipalign -f -p 4 module_unsigned.apk module_aligned.apk
apksigner sign --ks your.keystore --out Honor-InstallerBypass-v1.0.apk module_aligned.apk
```

## Project Structure

```
├── AndroidManifest.xml          # No xposed* meta-data (Modern API)
├── src/com/installerbypass/honor/
│   └── MainHook.java            # Entry: extends XposedModule
├── META-INF/xposed/
│   ├── java_init.list           # Entry class FQCN
│   ├── module.prop              # minApiVersion=102, staticScope=true
│   └── scope.list               # com.android.packageinstaller
└── res/values/strings.xml       # Module description
```

## How It Works

The module hooks `PackageInstallerActivity.onResume()` and directly invokes the internal method `W0(true)` — the actual install entry point that sets `extra_is_security_check_passed=true` and launches the installation activity. This completely bypasses:

- Cloud security scanning
- SafeMode risk warnings
- Developer signature verification
- Risk confirmation checkboxes
- Parental control gates

Backup hooks cover security gate methods (`x0()`, `HnControlResult`), SafeMode activities, and risk dialogs in case the primary bypass path changes in future installer versions.

## Notes

- This module **disables all installation security checks** — only install APKs from trusted sources
- The target is a system app; the module works via runtime hooking (no system partition modification)
- Tested on Honor Magic series (**MagicOS 11**) with package installer **v14.0.39.307**

## License

MIT
