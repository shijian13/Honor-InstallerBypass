# Honor InstallerBypass

[English](README.md) | **简体中文**

LSPosed 模块（Modern libxposed API 102），用于跳过荣耀系统安装程序的全部安全检测并自动点击安装。

## 功能特性

- **直达安装** — Hook `PackageInstallerActivity.onResume()`，直接调用 `W0(true)` 启动安装，跳过所有 UI 检测关卡
- **安全门控放行** — 强制 `x0()` 返回 `true`（免检测通道），覆写 `HnControlResult` 恒为放行
- **SafeMode 自动关闭** — 自动关闭安全模式风险警告底部弹窗
- **风险弹窗抑制** — 拦截风险提示对话框，自动勾选"我已了解"复选框

## 运行要求

- 已 Root 设备 + **LSPosed 2.2.0+**（libxposed API 102）
- **MagicOS 11**（荣耀）
- 目标：`com.android.packageinstaller`（荣耀系统安装程序 **v14.0.39.307**）

## 安装方法

1. 从 [Releases](../../releases) 下载 `Honor-InstallerBypass-v1.0.apk`
2. 安装 APK
3. 打开 LSPosed 管理器 → 模块 → 启用 **Honor InstallerBypass**
4. 作用域自动设为 `com.android.packageinstaller`（staticScope）
5. **重启**设备
6. 安装任意 APK，安全检测自动跳过

## 构建方法

无需 Gradle。构建链：`javac → d8 → aapt2 → zipalign → apksigner`

```bash
# 前置条件：JDK 17、Android SDK（build-tools + platforms）、libxposed API 102 AAR

# 1. 获取 libxposed API 102 classes.jar（仅编译期引用，不打包进 APK）
#    从 Maven Central 下载：io.github.libxposed:api:102.0.0

# 2. 编译
javac -encoding UTF-8 -source 17 -target 17 \
  -classpath "$ANDROID_JAR:libxposed-api-102.jar" \
  -d build/classes src/com/installerbypass/honor/MainHook.java

# 3. DEX（只转你自己的类，不含 API）
d8 --release --lib "$ANDROID_JAR" --output build/dex \
  build/classes/com/installerbypass/honor/MainHook.class

# 4. 打包资源
aapt2 compile --dir res -o build/res.zip
aapt2 link -o build/base.apk -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml build/res.zip --auto-add-overlay

# 5. 注入 DEX + META-INF/xposed/
#    classes.dex → APK 根目录
#    META-INF/xposed/{java_init.list, module.prop, scope.list} → APK

# 6. 签名
zipalign -f -p 4 module_unsigned.apk module_aligned.apk
apksigner sign --ks your.keystore --out Honor-InstallerBypass-v1.0.apk module_aligned.apk
```

## 项目结构

```
├── AndroidManifest.xml          # 无 xposed* meta-data（Modern API）
├── src/com/installerbypass/honor/
│   └── MainHook.java            # 入口：extends XposedModule
├── META-INF/xposed/
│   ├── java_init.list           # 入口类全限定名
│   ├── module.prop              # minApiVersion=102, staticScope=true
│   └── scope.list               # com.android.packageinstaller
└── res/values/strings.xml       # 模块描述
```

## 工作原理

模块 Hook `PackageInstallerActivity.onResume()` 并直接调用内部方法 `W0(true)` —— 这是真正的安装入口，会设置 `extra_is_security_check_passed=true` 并启动安装流程。从而完全绕过：

- 云端安全扫描
- SafeMode 风险警告
- 开发者签名校验
- 风险确认复选框
- 家长控制关卡

备用 Hook 覆盖安全门控方法（`x0()`、`HnControlResult`）、SafeMode Activity 和风险弹窗，以防未来安装器版本更换主路径。

## 注意事项

- 本模块**关闭全部安装安全检测** —— 请只安装来源可信的 APK
- 目标是系统应用，模块通过运行时 Hook 工作（不修改系统分区）
- 已在荣耀 Magic 系列（**MagicOS 11**）+ 安装程序 **v14.0.39.307** 上测试

## 许可证

MIT
