# Lianx校园（Lianx-Campus）Code Wiki

> **仓库**：<https://github.com/1401646812las-cpu/Lianx-Campus.git>
> **版本**：v1.7.1（versionCode 31）　**License**：MIT
> **定位**：纯本地、无广告、无需注册的高颜值"液态玻璃"大学课表与校园工具箱（Android 原生应用）
> **本文档基于仓库源码梳理生成，梳理基准为仓库 HEAD 快照。**

---

## 目录

1. [项目概览](#1-项目概览)
2. [技术栈与构建环境](#2-技术栈与构建环境)
3. [项目整体架构](#3-项目整体架构)
4. [目录结构](#4-目录结构)
5. [主要模块职责](#5-主要模块职责)
6. [关键类与函数说明](#6-关键类与函数说明)
7. [核心数据流](#7-核心数据流)
8. [依赖关系](#8-依赖关系)
9. [运行与构建方式](#9-运行与构建方式)
10. [测试体系](#10-测试体系)
11. [安全与隐私设计](#11-安全与隐私设计)
12. [附录：仓库其他资产](#12-附录仓库其他资产)

---

## 1. 项目概览

### 1.1 项目简介

Lianx校园（工程名 `DongdianTimetableNext`，应用包名 `io.dongdian.timetable.next`）是一款面向大学生的 Android 课表与校园工具应用，核心特点：

- **纯本地运行**：课表、考试、待办等数据全部保存在本机，无后端采集；唯一的外部数据为教务网页导入与 Open-Meteo 实时天气。
- **两个独立发行版**：通过 Gradle Product Flavors 区分，可同机共存安装。
  - **东电专供版（neepu）**：面向东北电力大学，支持东电官方 OAuth2 单点免密直导课表/成绩、空教室查询、楼宇查询、校园 AED 等校本功能。
  - **全国通用版（national）**：包名后缀 `.national`，内置全国高校通用网页教务导入（自动识别正方 `jwglxt`、强智 `jsxsd`、URP、青果、树维等主流教务系统）。
- **液态玻璃视觉体系**：基于 Kyant0/backdrop 库自研一套玻璃材质组件（模糊、折射、高光、按压缩放）。
- **核心功能**：周课表、今日日程、备考提醒、待办管理、群消息智能提炼、后台精确闹钟弹窗、6 款桌面小组件（含可换装像素桌宠"电小松"）、纯本地工具箱（Word/多图转 PDF、证件照压缩、目标分计算、番茄钟、喝水打卡、随机选餐）等。

### 1.2 项目渊源

主框架基于 [f3ngka0/youwu](https://github.com/f3ngka0/youwu)（MIT）发展而来；教务导入模块承自 WakeupSchedule_Kotlin 系（Apache 2.0）；液态玻璃组件基于 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache 2.0）。

---

## 2. 技术栈与构建环境

| 类别 | 技术/版本 |
| :--- | :--- |
| 语言 | Kotlin 2.4.10（JVM Target 17） |
| UI 框架 | Jetpack Compose（Compose BOM 2025.12.01，Material 3） |
| 构建体系 | Gradle 8.14.3（Wrapper）+ AGP 8.13.2，Kotlin DSL |
| 最低/目标 SDK | minSdk 26 / compileSdk 36 / targetSdk 36 |
| 状态持久化 | DataStore Preferences + 私有目录 JSON 文件（kotlinx.serialization 1.11.0） |
| 网络 | OkHttp 4.12.0（仅更新检查/天气；教务导入走 WebView） |
| 后台任务 | AlarmManager（精确闹钟）+ WorkManager 2.11.2 |
| 玻璃视觉 | io.github.kyant0:backdrop 1.0.6 + io.github.kyant0:shapes 1.2.0 |
| 反编译/混淆 | R8 9.1.56（`settings.gradle.kts` 显式注入），Release 开启 minify + shrinkResources |
| 测试 | JUnit 4.13.2、OkHttp MockWebServer、org.json；网页解析测试用 Node.js + jsdom |
| 模块结构 | **单模块工程**，仅 `:app` |

**环境要求**（见根目录 `BUILD.md`）：JDK 17、Android SDK Platform 36、Build-Tools 36.0.0、Platform-Tools。

---

## 3. 项目整体架构

应用采用经典的**分层 + 自研 Tab 路由**结构，未引入 Room/Hilt 等重型框架，数据层以"Repository + JSON 文件缓存 + DataStore 设置"构成：

```mermaid
flowchart TB
    subgraph UI["UI 层（Jetpack Compose）"]
        MA["MainActivity / TimetableApp<br/>应用入口"]
        MS["MainScaffold<br/>自研 Tab 路由"]
        S1["schedule 周课表"]
        S2["day 今日日程"]
        S3["tools 工具箱"]
        S4["profile 我的/设置"]
        S5["import 教务导入<br/>Dongdian/NationalImportActivity"]
        GLASS["glass 液态玻璃组件库"]
    end

    subgraph VM["状态层"]
        MV["MainViewModel<br/>全局单一状态容器"]
    end

    subgraph DATA["数据层 data/"]
        DONG["dongdian 东电教务导入仓库"]
        LOCAL["local 本地存储仓库群"]
        MODEL["model 核心数据模型"]
        TODO["todo 待办/群消息提炼"]
        UPD["update 更新检查"]
    end

    subgraph SYS["系统层"]
        W["widget 桌面小组件<br/>RemoteViews"]
        N["notify 闹钟提醒<br/>AlarmManager"]
        SEC["security 安全自检"]
        ASSETS["assets JS 注入脚本"]
    end

    UI --> VM --> DATA
    DONG -->|"WebView + JS 注入"| ASSETS
    DONG --> MODEL
    LOCAL --> MODEL
    W --> LOCAL
    N --> LOCAL
```

**架构要点**：

1. **无 ViewModel 泛滥**：仅 `ui/MainViewModel.kt` 一个全局状态容器（另有 `profile/ProfileInfoViewModel.kt` 处理"我的"页），UI 各页面通过 Compose 状态直接读写仓库。
2. **导航为自研结构**：顶层是 `DongdianTab` 枚举驱动的四个 Tab（课表/日程/工具/我的），二级页面用自研 `PageStack`（返回栈）管理，未使用 Navigation Compose 图谱（依赖虽引入）。
3. **导入与解析分离**：JS 注入脚本（assets 下的 `.js`）负责在教务网页 DOM 中提取 payload，Kotlin 侧负责解析、校验与建模。
4. **小组件与主 App 解耦**：小组件通过直接读取本地缓存 JSON + `GlassWidgetRenderer` 渲染 RemoteViews，与 UI 层无直接依赖。

---

## 4. 目录结构

```
Lianx-Campus/
├── app/                          # 唯一源码模块
│   └── src/
│       ├── main/
│       │   ├── java/com/fengkao/timetable/   # 全部 Kotlin 源码（120 个文件）
│       │   │   ├── MainActivity.kt           # 启动 Activity（LAUNCHER）
│       │   │   ├── TimetableApp.kt           # Application 入口
│       │   │   ├── data/                     # 数据层（dongdian/local/model/todo/update）
│       │   │   ├── notify/                   # 闹钟提醒（上课/待办）
│       │   │   ├── security/                 # 反调试/防Hook自检
│       │   │   ├── ui/                       # Compose 界面层（glass/navigation/import/…）
│       │   │   └── widget/                   # 桌面小组件（6 款 Provider + 渲染器）
│       │   ├── assets/                       # JS 注入脚本、天气示例、教程 PDF 等
│       │   ├── res/                          # widget 布局 xml、壁纸、深浅色资源
│       │   └── AndroidManifest.xml           # 组件与权限声明
│       ├── demo/                             # demo 构建变体（虚构数据演示页 DemoActivity）
│       └── test/                             # 单元测试（data/ui）
├── design/                       # 设计参考资源
├── docs/                         # RELEASE_NOTES-*.md、SCREENSHOTS.md、截图
├── gradle/libs.versions.toml     # 依赖版本目录（Version Catalog）
├── scripts/prepare_public_release.py   # 发布预处理脚本
├── BUILD.md / README.md / THIRD_PARTY_NOTICES.md
├── keystore.properties.example   # 签名配置模板（真实 jks/properties 不入库）
├── build.gradle.kts / settings.gradle.kts / gradle.properties
└── gradlew(.bat)
```

Kotlin 源码按包的文件分布（共 120 个）：`widget` 11、`profile` 11、`tools` 11、`data/local` 11、`glass` 6、`schedule` 6、`import` 5、`data`+`data/dongdian`+`data/model` 14、其余为各页面单文件。

---

## 5. 主要模块职责

### 5.1 应用入口（根包）

| 文件 | 职责 |
| :--- | :--- |
| `TimetableApp.kt` | Application 子类，应用级初始化（通知通道、安全自检等） |
| `MainActivity.kt` | 唯一 LAUNCHER Activity，承载 Compose 宿主与全局主题 |
| `ui/MainScaffold.kt` | 主脚手架：按 `DongdianTab` 渲染四大页面，管理 Tab 状态 |
| `ui/MainViewModel.kt` | 全局状态容器：课表快照、设置、周次计算等 |
| `ui/LaunchSplashOverlay.kt` | 3 秒琉璃启动动画（`holdSplash` Gradle 属性可控制停留） |

### 5.2 数据层 `data/`

| 子包 | 职责 |
| :--- | :--- |
| `data/dongdian/` | 东电教务导入：OAuth2 单点入口链接、课表/成绩页面 JS payload 解析、导入仓库 |
| `data/local/` | 本地持久化仓库群：课表缓存、成绩缓存、待办、课程变更、课程笔记、备份、分享码、设置、加密 |
| `data/model/` | 核心数据模型：`CourseBlock`（课程格子）、`Academics`、`CourseChange`、`CourseMeta` |
| `data/todo/` | 待办数据结构 + 群消息智能提炼（`GroupNoticeExtractor`：从粘贴的长通知中提取事项与截止时间） |
| `data/update/` | 应用内更新检查（`UpdateChecker`） |
| `data/`（根文件） | `CampusSchedule`（日程聚合）、`CampusWeather`（Open-Meteo 天气）、`TermCalculator`（学期周次计算）、`PixelPet*` 三件套（像素桌宠"电小松"的引擎/渲染/像素画） |

**持久化方案**：无数据库。课表等结构化数据以 `kotlinx.serialization` 序列化为 JSON 存入应用私有目录（`ScheduleCache` 支持按学期多份快照），轻量键值设置用 DataStore Preferences（`SettingsStore`），备份导出/导入走 `ScheduleBackup`，跨设备分享用 `ScheduleShareCodec` 编码为分享码。

### 5.3 提醒层 `notify/`

| 文件 | 职责 |
| :--- | :--- |
| `ClassReminders.kt` | 上课提醒：`AlarmManager.setExactAndAllowWhileIdle` 注册精确闹钟；`ClassReminderReceiver`（广播接收器）触发 `handle()` 计算下一节课并发送高优先级通知，点击跳转 `MainActivity` 定位课程；监听 `BOOT_COMPLETED`/时间变更重排 |
| `NoteReminders.kt` | 待办/笔记提醒：支持提前几小时/几天/每天重复；`NoteReminderReceiver` 处理 tick 与重排 |

### 5.4 安全层 `security/`

| 文件 | 职责 |
| :--- | :--- |
| `AppSecurityGuard.kt` | Release 包运行时自检：① 检测 `FLAG_DEBUGGABLE` 与调试器连接；② `detectHookArtifacts()` 计算安装包 SHA-256 签名指纹、扫描 Xposed 类与 `/proc/self/maps` 中的 Frida/Xposed 特征；命中风险即终止进程 |

### 5.5 小组件层 `widget/`（6 款）

| 文件 | 职责 |
| :--- | :--- |
| `WidgetProviders.kt` | `BaseWidgetProvider` 基类（统一处理 `onUpdate/onOptionsChanged/onDisabled`）+ 6 款 Provider 注册；Manifest 中实际注册：`Widget2x2Provider`、`Widget4x2Provider`、`Widget4x4Provider`（周课表）、`WidgetDayFocusProvider`（今日聚焦）、`WidgetVerticalDayProvider`（2×3 竖版粉彩课表，支持 ‹/› 翻看未来 14 天 + 天气）、`WidgetPetBuddyProvider`（像素桌宠） |
| `WidgetUpdater.kt` | 更新核心：加载最新课表与设置 → 生成 `CampusWidgetSnapshot` → `GlassWidgetRenderer.render()` 产出 RemoteViews → 写入 AppWidgetManager 并调度下次刷新 |
| `GlassWidgetRenderer.kt` | 用 Canvas 绘制玻璃质感小组件画面 |
| 其余 | `WidgetAlarm`（刷新调度）、`WidgetClicks`（点击路由）、`WidgetPinning`（引导添加）、`WidgetSizing`（尺寸适配）、`WidgetStyle`/`WidgetText`（样式与文案）、`WidgetWeather`（天气接入） |

### 5.6 UI 层 `ui/`

| 子包 | 职责 |
| :--- | :--- |
| `ui/glass/` | 自研液态玻璃组件库（6 文件）：`LiquidGlassSurface`（核心玻璃材质：blur/vibrancy/lens/highlight/shadow，基于 backdrop）、`GlassCard`、`LiquidPress`（按压反馈）、`DampedDragAnimation`（阻尼拖拽）、`DragGestureInspector`、`InteractiveHighlight` |
| `ui/navigation/` | `DongdianTab`（顶层 Tab 枚举：Courses/Day/Tools/Profile）、`PageStack`（二级页面返回栈） |
| `ui/schedule/` | 周课表页：`ScheduleScreen`（主页，合并教务课表+自定义课程）、`ScheduleGrid`（按月/星期/日期/节次渲染课程与考试网格）、`ScheduleArrange`（时间轴编排）、`CourseIcons`、`CourseNotes`+`NoteViewSheet`（课程笔记） |
| `ui/import/` | 教务导入 UI：`DongdianImportActivity`（东电 OAuth2 流程）、`NationalImportActivity`（全国通用网页教务）、`SchoolWebView`（加固 WebView 适配器）、`ScheduleSourceSheet`（来源选择）、`ScheduleShareDialogs`（分享码） |
| `ui/day/` | 今日课程页 `DayScreen`（当日课程、考试、待办聚合） |
| `ui/grades/` | 成绩页 `GradesScreen`（读取东电成绩 + 本地 `GradeCache`） |
| `ui/stats/` | 统计页：`StatsCalculator` + `StatsScreen`（学业/健康统计） |
| `ui/todo/` | 待办编辑/列表弹层 `CampusTodoSheets` |
| `ui/tools/` | 纯本地工具箱（11 文件）：`CampusToolsScreen`（入口）、`DocWorkshopScreen`+`LocalDocxTools`（Word/多图转 A4 PDF）、`ImageToolsScreens`+`LocalImageTools`（证件照压缩）、`TargetGradeScreen`（期末目标分计算）、`TimerScreens`+`CampusToolAlarms`（番茄钟/喝水打卡）、`MealPickerScreen`（今天吃什么）、`CampusWebActivity`（校园网页直达，带 FLAG_SECURE）、`TutorialPdfActivity`（内置 15 页图文教程 PDF） |
| `ui/profile/` | "我的"页（11 文件）：设置中心、上课提醒设置、壁纸设置与裁切器（`WallpaperCropperDialog`/`WallpaperSettingsPage`）、小组件样式中心（`WidgetStyleCenter`）、备份操作（`BackupActions`）、二级详情页（`ProfileDetailPages`/`ProfileNavigation`）、`ProfileInfoViewModel` |
| `ui/campus/` | 校本功能展示（东电专属：空教室/楼宇/AED 入口）+ 像素桌宠头像（`PixelPetAvatar`） |
| `ui/discover/` | 发现页 `DiscoverScreen`（CARSI 学术资源等） |
| `ui/onboarding/` | 首次启动引导气泡 `GuideCallout`（进度存于 `OnboardingProgress`/`WelcomeProgress`） |
| `ui/theme/` | 主题系统：`Theme.kt`（`ThemeMode` 跟随系统/浅色/深色，`TimetableTheme` 切换 MaterialTheme）、`Colors.kt`（东电版/通用版配色）、`Wallpaper.kt`（课表画框壁纸取色） |
| `ui/update/` | 更新弹窗 UI `UpdateUi` |

---

## 6. 关键类与函数说明

### 6.1 数据模型

| 类 | 位置 | 说明 |
| :--- | :--- | :--- |
| `CourseBlock` | `data/model/Models.kt` | **全应用最核心的数据结构**：课程名、地点、教师、校区、星期（day）、节次（startNode/endNode）、周次集合、班级名与稳定 key。导入解析、本地存储、UI 渲染、小组件绘制共用 |
| `Academics` | `data/model/Academics.kt` | 学业数据聚合（课表 + 考试安排等） |
| `CourseChange` / `CourseMeta` | `data/model/` | 课程调课变更记录 / 课程元信息（类型、颜色、自定义课程） |

### 6.2 教务导入链路

| 类/函数 | 位置 | 说明 |
| :--- | :--- | :--- |
| `SchoolLinks` | `data/dongdian/SchoolLinks.kt` | 东电 OAuth2 单点直达入口 URL、legacy URL 升级、`/jsxsd/` 课表页识别、导入 WebView 的域名白名单 |
| `DongdianImportRepository` | `data/dongdian/DongdianImportRepository.kt` | 导入仓库：接收 JS 提取的 payload，落库为本地课表缓存 |
| `DongdianSemester` | `data/dongdian/DongdianSemester.kt` | 课表 JSON 解析器：校验 `status=="ready"` → 解析学期、最大周、课程列表 → 映射为 `CourseBlock` |
| `DongdianGrades` | `data/dongdian/DongdianGrades.kt` | 成绩页面 payload 解析 |
| `national_timetable_extract.js` | `assets/` | 全国通用版网页解析脚本（jsdom 单测覆盖） |
| `dongdian_timetable.js` / `dongdian_grades.js` / `dongdian_page_stage.js` | `assets/` | 东电版 DOM 提取脚本与页面阶段识别脚本 |
| `SchoolWebView` | `ui/import/SchoolWebView.kt` | 加固 WebView：禁 JS 调试/混合内容、仅放行白名单域名、非白名单请求拦截或强升 HTTPS；加载完成后执行 `pageStageScript` 判定 `session-required / unauthorized / timetable / school-login / mobile-guide` 阶段并驱动导入流程 |
| `DongdianImportActivity` | `ui/import/DongdianImportActivity.kt` | 东电导入主流程：`FLAG_SECURE` 防截屏 → 加载阶段脚本 → 「读取整学期课表」时执行 `dongdian_timetable.js` 提取 payload → `DongdianSemester` 解析 → 建议开学周一 → 导入预览确认 |

### 6.3 本地存储仓库

| 类 | 位置 | 说明 |
| :--- | :--- | :--- |
| `ScheduleCache` | `data/local/ScheduleCache.kt` | 课表 JSON 缓存：`save()` 序列化 `CachedSchedule` 写入私有目录，按学期替换并保留历史快照；**小组件/提醒模块也直接读它** |
| `GradeCache` | `data/local/GradeCache.kt` | 成绩缓存 |
| `SettingsStore` | `data/local/SettingsStore.kt` | DataStore Preferences 设置仓库（主题模式、提醒开关、壁纸偏好等） |
| `CampusTodoStore` | `data/local/CampusTodoStore.kt` | 待办持久化 |
| `Crypto` | `data/local/Crypto.kt` | 本地敏感数据加解密工具 |
| `ScheduleBackup` / `ScheduleShareCodec` | `data/local/` | 全量备份导出/导入；课表分享码编解码 |
| `CourseChangeStore` / `CourseNoteStore` | `data/local/` | 调课变更 / 课程笔记存储 |

### 6.4 提醒与安全

| 类/函数 | 位置 | 说明 |
| :--- | :--- | :--- |
| `ClassReminders.handle()` | `notify/ClassReminders.kt` | 从 `ScheduleCache` 计算下一节待提醒课程 → 调度下一次精确闹钟 → 到点由 `ClassReminderReceiver` 发送通知 |
| `NoteReminders` | `notify/NoteReminders.kt` | 待办提前提醒与每日重复的调度逻辑 |
| `AppSecurityGuard` | `security/AppSecurityGuard.kt` | Release 启动自检入口：debuggable/调试器检测 + `detectHookArtifacts()`（签名 SHA-256、Xposed 类、maps 中 Frida 特征），异常即 `exitProcess` |

### 6.5 UI 关键组件

| 类/函数 | 位置 | 说明 |
| :--- | :--- | :--- |
| `MainScaffold` | `ui/MainScaffold.kt` | 按 `DongdianTab` 渲染 `ScheduleScreen / DayScreen / ToolsTabScreen / ProfileScreen` 四个 Tab |
| `ScheduleScreen` | `ui/schedule/ScheduleScreen.kt` | 周课表主页面：周次切换、日期条、导入/添加课程入口、`ClassPreview` 玻璃预览 |
| `ScheduleGrid` | `ui/schedule/ScheduleGrid.kt` | 课程/考试二维网格核心绘制（月份、星期、日期、节次时间轴） |
| `LiquidGlassSurface` | `ui/glass/LiquidGlassSurface.kt` | 玻璃材质核心：`liquidGlassSurface` 修饰符统一提供半透明面、SDF 折射、高光边与按压缩放 |
| `TimetableTheme` | `ui/theme/Theme.kt` | 主题入口：`ThemeMode`（跟随系统/浅色/深色）切换 `MaterialTheme` 并同步系统栏 |
| `GlassWidgetRenderer.render()` | `widget/GlassWidgetRenderer.kt` | 把 `CampusWidgetSnapshot` 绘制为 RemoteViews 画面 |

---

## 7. 核心数据流

### 7.1 课表导入流（以东电版为例）

```mermaid
sequenceDiagram
    participant U as 用户
    participant A as DongdianImportActivity
    participant W as SchoolWebView(加固WebView)
    participant JS as dongdian_*.js(assets)
    participant R as DongdianSemester/Repository
    participant C as ScheduleCache(JSON)

    U->>A: 选择东电导入(OAuth2单点)
    A->>W: 加载东电教务页(FLAG_SECURE,白名单)
    W->>JS: 每次加载完成执行 pageStageScript
    JS-->>W: 阶段(school-login/timetable/…)
    U->>W: 统一身份认证登录(密码只在校方HTTPS页输入)
    U->>A: 点击"读取整学期课表"
    A->>JS: 执行 dongdian_timetable.js
    JS-->>A: 课表JSON payload
    A->>R: 校验status==ready并解析
    R->>R: 映射为 CourseBlock + 建议开学周一
    U->>A: 预览确认导入
    A->>C: save()写入按学期JSON快照
    C-->>U: 课表页/小组件/提醒即时可用
```

### 7.2 上课提醒流

```
ScheduleCache(课表JSON)
      │  ClassReminders.handle() 计算下一节课
      ▼
AlarmManager.setExactAndAllowWhileIdle() ──到点──▶ ClassReminderReceiver
      │                                               │ handle()
      │ BOOT/TIME_SET/TIMEZONE 变更时重排              ▼
      └──────────────────────────────▶ 高优先级通知(弹窗提醒) → 点击进 MainActivity 定位课程
```

### 7.3 小组件刷新流

```
系统 APPWIDGET_UPDATE / 尺寸变化 / WidgetAlarm 定时
      ▼
BaseWidgetProvider.onUpdate() ─▶ WidgetUpdater：读取 ScheduleCache + SettingsStore
      ▼
CampusWidgetSnapshot（含课程/考试/天气）
      ▼
GlassWidgetRenderer.render() ─▶ RemoteViews ─▶ AppWidgetManager 更新 6 款小组件
      ▼
调度下次刷新 + WidgetWeather 拉取 Open-Meteo 天气
```

---

## 8. 依赖关系

### 8.1 内部模块依赖（:app 内部包间）

```mermaid
flowchart LR
    ui --> data
    ui --> ui_glass["ui.glass"]
    ui_import["ui.import"] --> data_dongdian["data.dongdian"]
    widget --> data_local["data.local"]
    notify --> data_local
    ui --> notify
    data_dongdian --> data_model["data.model"]
    data_local --> data_model
    security -.-> TimetableApp
    ui_profile["ui.profile"] --> widget
```

- `data.model` 是零依赖的底层公共模型，被数据层、UI 层、widget、notify 共同引用。
- `data.local` 是持久化枢纽：UI 读写、widget 刷新、闹钟计算全部经由它。
- `ui.glass` 是视觉基础设施，被 schedule/profile/tools 等页面复用。

### 8.2 外部依赖清单（`gradle/libs.versions.toml`）

| 依赖 | 版本 | 用途 |
| :--- | :--- | :--- |
| androidx.compose BOM / ui / material3 / foundation | 2025.12.01 | Compose UI 体系 |
| androidx.lifecycle (viewmodel/runtime) | 2.9.1 | ViewModel 与生命周期 |
| androidx.activity-compose | 1.13.0 | Compose Activity 桥接 |
| androidx.navigation-compose | 2.9.8 | 导航（辅助） |
| androidx.datastore-preferences | 1.2.1 | 设置持久化 |
| androidx.work-runtime-ktx | 2.11.2 | 后台任务 |
| io.github.kyant0:backdrop | 1.0.6 | 液态玻璃核心库 |
| io.github.kyant0:shapes | 1.2.0 | 形状组件 |
| com.squareup.okhttp3:okhttp | 4.12.0 | 更新检查/天气请求 |
| kotlinx-serialization-json | 1.11.0 | JSON 序列化 |
| com.android.tools:r8 | 9.1.56 | R8 混淆（Kotlin 2.4 兼容要求） |
| junit / mockwebserver / org.json | 4.13.2 / 4.12.0 / 20240303 | 单元测试 |

运行时数据源：**Open-Meteo**（天气，CC BY 4.0）；教务数据经 WebView 在校方 HTTPS 页面内获取，**不经 App 自有网络层**。

---

## 9. 运行与构建方式

### 9.1 环境准备

1. JDK 17、Android SDK Platform 36 + Build-Tools 36.0.0 + Platform-Tools；
2. 命令行构建需设置 `JAVA_HOME`、`ANDROID_HOME`（Android Studio 打开会自动配置 SDK）；
3. Gradle 版本由 Wrapper 固定为 8.14.3，无需另装；
4. Maven 仓库已配置阿里云镜像（国内网络友好）。

### 9.2 常用构建命令

```bash
# 东电专供版 Debug 包
./gradlew :app:assembleNeepuDebug

# 东电专供版 Release 混淆正式包
./gradlew :app:assembleNeepuRelease

# 全国通用版 Release 混淆正式包
./gradlew :app:assembleNationalRelease

# Debug 包 + 全部单元测试
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest

# 离线演示包（虚构数据，applicationId 后缀 .demo，可单独安装）
.\gradlew.bat :app:assembleDemo
```

产物位置：Debug → `app/build/outputs/apk/debug/`；Demo → `app/build/outputs/apk/demo/`。

### 9.3 运行演示页

```powershell
# screen 可设为 day / grades / profile，省略时打开课程页
adb shell am start -S -n io.dongdian.timetable.next.demo/com.fengkao.timetable.demo.DemoActivity --es screen grades
```

### 9.4 正式签名配置

1. 复制 `keystore.properties.example` 为根目录 `keystore.properties`，填入密钥库路径、密码与别名；
2. 签名密钥库 `.jks` 与凭据**仅保存在本地，绝不提交版本库**；
3. 未提供密钥时 Release 构建产出**未签名包**（构建脚本刻意不允许用调试签名冒充正式发布）。

---

## 10. 测试体系

| 层级 | 位置/工具 | 覆盖内容 |
| :--- | :--- | :--- |
| JVM 单元测试 | `app/src/test/java/com/fengkao/timetable/`（data/ui 两目录），JUnit 4 + MockWebServer + org.json | 数据解析、仓库逻辑、网络更新检查 |
| 网页解析测试 | Node.js + jsdom，`node --test qa/extractor.test.cjs`（需将 jsdom 加入 `NODE_PATH`） | `national_timetable_extract.js` 等注入脚本的教务页面提取逻辑 |
| 演示验证 | demo 变体 `DemoActivity` | 使用虚构数据独立验证 day/grades/profile 三个页面 |

运行单元测试示例：`./gradlew :app:testNeepuDebugUnitTest`

---

## 11. 安全与隐私设计

| 层面 | 实现 |
| :--- | :--- |
| 数据主权 | 零后端采集；课表/考试/待办/笔记仅存本机 |
| 密码安全 | 教务密码只在校方官方 HTTPS 页面输入，App 不保存不上传 |
| 传输安全 | 强制 HTTPS，`network_security_config` 仅信任系统根证书（防中间人抓包） |
| 导入 WebView | 域名白名单 + 混合内容禁止 + 非 https 强制升级 + FLAG_SECURE 防录屏截屏 |
| 系统加固 | Manifest 禁止 `adb backup` 导出本地数据 |
| 防逆向 | Release 开启 R8 深度混淆 + 日志剥离 |
| 运行时自检 | `AppSecurityGuard`：调试器/debuggable 检测、签名 SHA-256 校验、Xposed/Frida 特征扫描，异常即终止进程 |

---

## 12. 附录：仓库其他资产

| 路径 | 内容 |
| :--- | :--- |
| `assets/dongdian_page_stage.js` 等 3 个脚本 | 东电版教务页面注入脚本 |
| `assets/national_timetable_extract.js` | 全国通用版教务提取脚本 |
| `assets/xiaosong_tutorial.pdf` | 内置 15 页图文使用教程（首次启动自动展示） |
| `assets/campus_meal_samples.json` | "今天吃什么"抽签数据 |
| `docs/RELEASE_NOTES*.md` | 各版本发布说明（1.1 → 1.2.5） |
| `docs/SCREENSHOTS.md` + `docs/screenshots/` | 功能截图集（课表、课程管理、通知中心、健康统计等 20+ 张） |
| `design/` | 设计参考资源 |
| `scripts/prepare_public_release.py` | 公开发布预处理脚本 |
| `THIRD_PARTY_NOTICES.md` | 完整第三方许可文本（MIT / Apache 2.0 / CC BY 4.0） |
