# 电院 App · Android 客户端

广西电力职业技术学院校园工具「电院」的 Android 端，Kotlin + Jetpack Compose 实现。

> 本项目为个人学习与班级自用作品，与学校官方无关；综测、体测、二课等计算结果为参考值，非校方官方版本。

## 构建

```bash
./gradlew :app:testDebugUnitTest  # 单元测试
./gradlew :app:assembleRelease    # 正式发布包（需配置正式 release keystore）
./gradlew :app:assembleDebug      # 仅本地调试用，不可用于正式发布
```

> Debug 包带 `android:debuggable=true`，不得用于发布；正式包命令、签名配置与 CI 发布流程见 [BUILD.md](BUILD.md) 与仓库根目录 `README.md`。

签名相关文件（`keystore.properties`、`local.properties`、`*.jks`）只在本机保存，不进入仓库，也不进入 CI 日志；CI 通过 `RELEASE_KEYSTORE_BASE64`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD` 四个 Secrets 注入。

## 目录

| 路径 | 说明 |
| :--- | :--- |
| `app/src/main/java/com/fengkao/timetable/` | 主源码（包名沿用上游，改动会破坏已安装用户的覆盖升级，暂不重命名） |
| `app/src/demo/java/` | 演示数据与预览入口 |
| `app/src/test/java/` | 单元测试 |
| `design/` | 设计稿与视觉资源 |
| `dist/` | 本地构建产物与历史 APK，不参与发布 |

## 上游来源与许可

本模块衍生自上游 MIT 开源项目（f3ngka0/youwu → Lianx-Campus）。上游版权声明与 MIT 许可证原文完整保留于 `LICENSE`，第三方组件致谢见 `THIRD_PARTY_NOTICES.md`，上游资料归档见 `../docs/upstream/`。

上游来源与许可义务不因本项目更名而改变。

## 已知兼容约定

- 课表分享口令的历史前缀 `Lianx校园口令 DDKB1:` 保留在 `ScheduleShareCodec.kt` 中，仅用于识别与导入旧版口令，不做替换，否则老用户手里的旧口令会失效。
- `applicationId` 与 `namespace` 维持现状，重命名会导致已安装用户无法覆盖升级、本地数据丢失。
