# Lianx校园 (v1.7.1)

> **努力做大学生喜欢的干净 APP** · 纯本地、无广告、无需注册的高颜值液态玻璃大学课表与校园工具箱。
> 官方网站与最新版下载：[https://lianxing.me](https://lianxing.me)

Lianx校园 基于 Jetpack Compose 与液态玻璃视觉体系打造，提供 **东电专供版（东北电力大学）** 与 **全国通用版（全国高校适用）** 两个独立版本，支持同机共存安装。

---

## 版本说明

| 版本 | 适用人群 | 特色功能 |
| :--- | :--- | :--- |
| **Lianx校园（东电专供版）** | 东北电力大学在校生 | 东电官方 **OAuth2 单点免二次密码一键直导**（大一新生无需教务独立密码）、**空教室查询**、**楼宇查询**、**校园 AED**、**教务系统直达**、**学生画像**、CARSI 学术资源 |
| **Lianx校园通用版（全国版）** | 全国高校大学生 | 内置全国高校通用网页教务导入（自动识别正方新教务 `jwglxt` / 强智 `jsxsd` / URP / 青果 / 树维等主流教务）、全国高校 **CARSI 学术资源**、全部离线效率工具 |

---

## 核心功能一览

- **东电 OAuth2 单点免密直导**：支持账号密码、微信/企业微信扫码与企业微信二次验证，一次统一身份认证即可免二次密码直进教务读取整学期课表与成绩。
- **课表画框高清壁纸**：仅作用于课程页白边圆角课表画框（其余页面保持纯净浅/深色主题）；内置 4 款离线 1080×1920 精选壁纸并支持相册 3200px 超清原图导入，自带**完整原图 + 镂空课表白框裁切器**，自由拖动、双指/滑块缩放与护眼遮罩调节。
- **液态玻璃课表与日程**：支持周课表、今日课程、**备考提醒**（精确到起止时间与考场，自动映射在课表网格中）、**待办管理**（支持提前几小时/几天/每天提醒）、**群消息智能提炼**（粘贴冗长班级群通知，本机一键提取事项与截止时间）。
- **后台精确闹钟弹窗提醒**：基于 Android `AlarmManager` 精确闹钟与高优先级通知通道，息屏与后台同样准点顶部弹窗提醒上课、考试与截止待办。
- **6 款高颜值桌面小组件**：包含 **2×3 竖版粉彩课表（支持 ‹/› 连续翻看未来 14 天 + 实时天气）**、一周课表、今日聚焦、近日预告与可换装动态像素桌宠「电小松」。
- **纯本地校园工具箱**：Word / 多图转 A4 PDF、证件照按大小压缩、期末目标分计算、番茄专注钟、喝水打卡、今天吃什么随机抽签。
- **内置 15 页一页一步手机高清图文 PDF 教程**：离线原生渲染，首次启动在 3 秒琉璃启动动画结束后自动展示，也可随时在「我的」顶部查看。

---

## 隐私与安全

- **零后端采集**：所有课表、考试、待办与笔记均保存在本机；教务密码仅在校方官方 HTTPS 网页中输入，App 绝不保存或上传密码。
- **全链路安全加固**：强制 HTTPS 并仅信任系统根证书（`network_security_config` 防中间人抓包）、禁止 `adb backup` 导出本地数据、教务登录页启用 `FLAG_SECURE` 防录屏截屏，Release 正式包启用 R8 深度混淆、日志剥离与运行时反调试/防 Hook 自检。

---

## 构建说明

本项目使用 Gradle Product Flavors 区分版本：

```bash
# 编译东电专供版（Release 混淆正式包）
./gradlew :app:assembleNeepuRelease

# 编译全国通用版（Release 混淆正式包）
./gradlew :app:assembleNationalRelease

# 运行单元测试
./gradlew :app:testNeepuDebugUnitTest
```

正式签名配置请参考根目录的 `keystore.properties.example`（签名密钥库 `.jks` 与 `keystore.properties` 仅保存在本地，切勿提交至版本库）。

---

## 开源许可与致谢

本项目遵循 **MIT License** 开源，完整第三方许可文本见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)：

- 主框架基于 [f3ngka0/youwu](https://github.com/f3ngka0/youwu)（MIT License）
- 教务导入模块承自 [YZune/WakeupSchedule_Kotlin](https://github.com/YZune/WakeupSchedule_Kotlin) 与 [Matey-ace/wakeup-course-schedule](https://github.com/Matey-ace/wakeup-course-schedule)（Apache License 2.0）
- 液态玻璃视觉组件使用 [Kyant0/backdrop](https://github.com/Kyant0/AndroidLiquidGlass)（Apache License 2.0）
- 实时天气数据来自 [Open-Meteo](https://open-meteo.com/)（CC BY 4.0）
