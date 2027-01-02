# 电院（DianYuan）

专为**广西电力职业技术学院**打造的校园工具：Android 客户端与 Web 班级工具两个端。移动端仅维护 Android，iOS 端已移除。

> 本项目为个人学习与班级自用作品，与学校官方无关，数据仅供参考。

## 项目结构

| 目录 | 说明 |
| :--- | :--- |
| `DianYuan-Android/` | Android 客户端（电院 App，Kotlin + Jetpack Compose），衍生自上游 MIT 开源项目 |
| `src/`、`index.html`、`vite.config.ts` | Web 班级工具前端（Vue 3 + Vite + TypeScript + Pinia + Dexie） |
| `server/` | 后端无状态代理（Node.js 20，零第三方依赖，仅内置模块） |
| `docs/upstream/` | 上游开源资料归档（CodeWiki、上游 README），只作参考，不属于本项目产物 |

## Web 端

```bash
npm install      # 安装依赖
npm run dev      # 本地开发
npm run build    # 构建产物到 dist/
```

后端密钥等敏感配置通过环境变量注入（如 `FEISHU_APP_SECRET`），不进入代码仓库。

## Android 端

```bash
cd DianYuan-Android
./gradlew :app:assembleDebug     # 仅本地调试用，产物不可用于正式发布
./gradlew :app:testDebugUnitTest # 运行单元测试
./gradlew :app:assembleRelease   # 正式发布包（需配置正式签名）
```

> `assembleDebug` 带有 `android:debuggable=true`，会使自研安全守卫失效，**不得用于发布**。正式包必须使用 `:app:assembleRelease` 并由正式 release keystore 签名；未配置有效密钥时流水线与本地构建都不可发布。

签名配置参考 `DianYuan-Android/keystore.properties.example`，`keystore.properties`、`local.properties`、`.jks` 密钥库均只在本地保存，请勿提交。CI 通过 GitHub Secrets 注入：`RELEASE_KEYSTORE_BASE64`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD`。

## 应用更新与发布

Android 客户端内置「检查更新」：启动动画结束后自动检测，也可在「我的 → 关于与支持 → 检查更新」手动触发。检测到新版本时弹出更新对话框，支持应用内下载 APK 并调起系统安装器。

### 更新源

更新清单放在仓库根目录的 `update.json`，客户端按以下顺序读取（前者失败自动回退）：

1. `https://cdn.jsdelivr.net/gh/thenell-1/dianyuan@main/update.json`
2. `https://raw.githubusercontent.com/thenell-1/dianyuan/main/update.json`

> 仓库需为公开仓库；jsDelivr 首次推送后可能有数小时缓存，急用时可临时依赖 GitHub raw。

`update.json` 字段说明：

| 字段 | 说明 |
| :--- | :--- |
| `versionCode` | 整数版本号，与 `app/build.gradle.kts` 的 `versionCode` 比对，大于当前值才提示更新 |
| `versionName` | 展示用版本号，如 `"1.0.4"` |
| `apkUrl` | APK **直链**（GitHub Release 附件等可直链下载的地址） |
| `giteeApkUrl` | 国内 Gitee Release 直链，作为 GitHub 不可用时的主兜底通道 |
| `quarkUrl` | 夸克网盘分享页，作为访问不了 GitHub 时的手动下载兜底 |
| `changelog` | 更新说明，支持多行（`\n` 换行） |
| `force` | `true` 时对话框不可「稍后」，仅保留更新与网盘入口 |

### 发布新版本流程

1. 修改 `DianYuan-Android/app/build.gradle.kts`，递增 `versionCode` 与 `versionName`。
2. 正式包只走 release 变体：`./gradlew :app:assembleRelease`（本地需配置 `DianYuan-Android/keystore.properties` 与正式密钥库；CI 则推送 `v{versionName}` 标签，由 `.github/workflows/android-release.yml` 注入 Secrets 构建 release 并校验无 `DEBUGGABLE`、证书非 Debug 后上传）。
3. 产物位于 `DianYuan-Android/app/build/outputs/apk/release/`，CI 会重命名为 `dianyuan-{versionName}.apk` 并上传到 GitHub Release（tag 为 `v{versionName}`），拿到直链。
4. 同步修改根目录 `update.json` 的 `versionCode`、`versionName`、`apkUrl`、`changelog`，提交并推送。
5. 已安装旧版本的用户下次启动即可收到更新提示。
6. 签名迁移（D-1 = A）：v1.0.5 起改用新的正式 release keystore，旧版 debug 签名包无法直接覆盖升级；更新说明与 `update.json` 需写明「导出备份 → 卸载旧包 → 安装新包」的一次性步骤。

### 关于夸克网盘兜底

夸克网盘分享页（`https://pan.quark.cn/s/...`）是网页地址，**不是可直链下载的 APK 地址**，无法作为 `apkUrl` 使用，因此放在 `quarkUrl` 中，仅用于「弹窗内点击跳转浏览器打开网盘手动下载」。若要完全依赖网盘分发，请自行获取文件可直链下载的真实地址后再填入 `apkUrl`。

## 数据与隐私

- 客户端不保存教务账号密码，账号仅在官方教务页面内由用户输入；登录页不注入脚本、不读取密码字段。
- 因学校教务 CAS 链路会 302 降级到明文 HTTP，仅对 `ids.gxdlxy.com` 与 `jw.gxdlxy.com` 两个精确主机名放行 HTTP；其余域名强制 HTTPS 且仅信任系统 CA，不放行子域通配。
- 课表、成绩、待办等数据默认保存在本机，不主动上传。
- 综测、体测、二课等计算工具结果为参考值，非校方官方版本。

## 名称说明

- 本项目对外统一使用「电院 / DianYuan」，产品名、模块名、发布产物均以此命名。
- 历史名称「Lianx校园」仅指上游衍生来源，不再作为本项目的产品名或模块名使用。
- 课表分享口令中的 `Lianx校园口令 DDKB1:` 前缀属于兼容契约，代码内保留，用于识别与导入旧版口令，不做替换。

## 开源许可

本项目遵循 [MIT License](LICENSE)。Android 端第三方组件许可见 [THIRD_PARTY_NOTICES.md](DianYuan-Android/THIRD_PARTY_NOTICES.md)，上游项目版权归其作者所有；上游来源与许可义务不因本项目更名而改变。
