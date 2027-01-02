# 构建电院 Android 客户端

## 环境要求

| 组件 | 要求 |
| :--- | :--- |
| JDK | **推荐 JDK 17 或 JDK 21**（Gradle 8.14.3 已验证可用）；JDK 25 会导致 Kotlin DSL 解析失败，请勿使用 |
| Android SDK | Platform 36、Build-Tools 36.0.0、Platform-Tools |
| Gradle | 由 Wrapper 提供 Gradle 8.14.3，无需单独安装 |
| Node.js（可选） | 仅用于手动运行抓取脚本的语法检查，构建与单测不需要 |

先配置环境变量 `JAVA_HOME` 与 `ANDROID_HOME`（或写入 `DianYuan-Android/local.properties` 的 `sdk.dir`，本机私有文件，不提交）。

```powershell
# 示例：按本机实际 JDK 路径修改，JDK 17 / 21 均可
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
```

## Debug、单元测试和 Demo

在 `DianYuan-Android` 目录执行：

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:assembleDemo
```

Debug 和 Demo APK 分别位于 `app/build/outputs/apk/debug/`、`app/build/outputs/apk/demo/`。Debug 使用标准调试签名，**仅用于本地调试，禁止用于发布**（debug 包带 `android:debuggable=true`，会使 `AppSecurityGuard` 失效）。

离线演示包只使用虚构数据，可单独安装。用以下命令打开，`screen` 可设为 `day`、`grades`、`profile`，省略时打开课程页：

```powershell
adb shell am start -S -n io.dongdian.timetable.next.demo/com.fengkao.timetable.demo.DemoActivity --es screen grades
```

课表解析脚本 `app/src/main/assets/national_timetable_extract.js` 可由 Kotlin 单测通过构造 payload 间接校验，日常回归以 `:app:testDebugUnitTest` 为准。

## 正式发布包（Release）

正式包命令：

```powershell
.\gradlew.bat :app:assembleRelease
```

- 签名配置从 `DianYuan-Android/keystore.properties` 读取，格式见 `keystore.properties.example`：`storeFile`、`storePassword`、`keyAlias`、`keyPassword`。密钥库与凭据只保存在本机，严禁提交。
- 未提供有效密钥时只生成未签名 release，**不能被当作正式包上传或发布**。
- CI（`.github/workflows/android-release.yml`）在推送 `v*` 标签时自动构建 release，并从 Secrets 读取 `RELEASE_KEYSTORE_BASE64`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD` 临时还原 `timetable-release.jks` 与 `keystore.properties`，构建后校验 APK 无 `DEBUGGABLE`、签名证书非 Android Debug，任何一项失败即终止发布。
- 发布自检命令（本机可用 Build-Tools 手动复核）：

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:ANDROID_HOME\build-tools\36.0.0\aapt2" dump badging app\build\outputs\apk\release\app-release.apk | Select-String debuggable
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner" verify --verbose --print-certs app\build\outputs\apk\release\app-release.apk
```

第一条无输出、第二条证书 Owner 不是 `CN=Android Debug` 才算通过。
