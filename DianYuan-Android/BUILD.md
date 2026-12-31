# 构建东电课表

需要 JDK 17、Android SDK Platform 36、Build-Tools 36.0.0 和 Platform-Tools。Gradle Wrapper 会提供 Gradle 8.14.3。打开 Android Studio 后配置 SDK，或在命令行设置 `JAVA_HOME` 和 `ANDROID_HOME`。

## Debug、单元测试和 Demo

在 Windows 的工程根目录执行：

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:assembleDemo
```

Debug 和 Demo APK 分别位于 `app/build/outputs/apk/debug/`、`app/build/outputs/apk/demo/`。Debug 使用标准调试签名。

离线演示包只使用虚构数据，可单独安装。用以下命令打开，`screen` 可设为 `day`、`grades`、`profile`，省略时打开课程页：

```powershell
adb shell am start -S -n io.dongdian.timetable.next.demo/com.fengkao.timetable.demo.DemoActivity --es screen grades
```

网页解析测试使用 Node.js 和 jsdom。将已安装的 jsdom 加到 `NODE_PATH` 后执行 `node --test qa/extractor.test.cjs`。

Release 如需签名，请按 `keystore.properties.example` 配置本地密钥库。签名文件和凭据应保存在本机。
