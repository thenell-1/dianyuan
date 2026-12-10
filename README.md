# 电院（dianyuan）

专为**广西电力职业技术学院**打造的校园一站通：包含 Web 班级工具与 Android 客户端两个端。

> 本项目为个人学习与班级自用作品，与学校官方无关，数据仅供参考。

## 项目结构

| 目录 | 说明 |
| :--- | :--- |
| `src/`、`index.html`、`vite.config.ts` | Web 班级工具前端（Vue 3 + Vite + TypeScript + Pinia + Dexie） |
| `server/` | 后端无状态代理（Node.js 20，零第三方依赖，仅内置模块） |
| `Lianx-GXDLXY/` | Android 客户端（Kotlin + Jetpack Compose，基于 Lianx 校园 MIT 版本二次开发） |
| `public/` | 前端静态资源 |

## Web 端

```bash
npm install      # 安装依赖
npm run dev      # 本地开发
npm run build    # 构建产物到 dist/
```

后端密钥等敏感配置通过环境变量注入（如 `FEISHU_APP_SECRET`），不进入代码仓库。

## Android 端

```bash
cd Lianx-GXDLXY
./gradlew :app:assembleDebug     # 编译调试包
./gradlew :app:testDebugUnitTest # 运行单元测试
```

签名配置参考 `Lianx-GXDLXY/keystore.properties.example`，`keystore.properties`、`local.properties`、`.jks` 密钥库均只在本地保存，请勿提交。

## 数据与隐私

- 教务账号仅由用户在官方 HTTPS 页面中输入，客户端不保存密码。
- 课表、成绩、待办等数据默认保存在本机，不主动上传。
- 综测、体测、二课等计算工具结果为参考值，非校方官方版本。

## 开源许可

本项目遵循 [MIT License](LICENSE)。Android 端第三方组件许可见 [THIRD_PARTY_NOTICES.md](Lianx-GXDLXY/THIRD_PARTY_NOTICES.md)，上游项目版权归其作者所有。
