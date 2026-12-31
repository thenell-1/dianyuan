# Issue：v1.0.5 发布准备：四界面收敛复核与剩余缺口

> 用途：可直接粘贴到 GitHub / Gitee Issue 正文。核查基线：`main` @ `7bd6163`（2027-01-01 实测源码）。
> 本版按当前代码事实重写，替代此前基于「main 停于 v1.0.4、refactor 分支未合回」的旧版描述。

## 现状基线

| 项 | 现状 |
| :--- | :--- |
| 默认分支 | `main`，HEAD `7bd6163`（项目更名 DianYuan、上游资料归档、主链路收敛） |
| 版本号 | `versionCode = 11`、`versionName = "1.0.4"`（`DianYuan-Android/app/build.gradle.kts:19-20`，尚未递增） |
| 更新清单 | `update.json` 仍指向 `v1.0.4` APK，`giteeApkUrl` 为空字符串 |
| 远端 | `origin`（GitHub `thenell-1/dianyuan`）与 `gitee`（`TheNell/dianyuan`）均与本地 main 一致 |
| 分支 | `refactor/stage1-android-only` 仅存本地、从未推送，与 main 已分叉（含 `.draft/ui-audit/*.png`、问卷 docx/pdf） |

## 已完成项复核（源码实测）

《电院 App 四界面优化方案》所列任务，已在 `7bd6163` 落地，逐项附证据：

| 任务 | 结论 | 证据 |
| :--- | :--- | :--- |
| 我的页去重（删 TOOLS/AI/INSIGHTS/COURSES/TOOL_ORDER 五页与 `dayNewLayout`） | 已完成 | `ProfileNavigation.kt:3-7` 枚举收敛为 8 项；`TOOL_ORDER`/`dayNewLayout` 全仓 0 命中；`ProfileScreen.kt:108/127/131` 首页三组 |
| `IMPORT` 并入 `SCHEDULE` | 已完成 | 枚举无 `IMPORT`，同步项作为「教务同步」分组落在 `ProfileScreen.kt:157` |
| 工具箱排序迁入工具箱编辑态 | 已完成 | `CampusToolsScreen.kt:106` 编辑态内挂 `ToolOrderPage`，我的页不再有该入口 |
| 课程页顶部双大按钮去重 | 已完成 | `ScheduleScreen.kt:311-316` 仅保留 34dp 圆形「+」；导入/刷新/搜索/回到本周收敛为 `:397-418` 四个 34dp 图标 |
| 周次 Sheet 升级为教学周历 | 已完成 | `ScheduleScreen.kt:524-632`：每周起止日期（`:591`）、休（`:596-609`）与班（`:611-622`）标记、点击跳周（`:562-565`）、口径声明（`:627-632`） |
| 日程页结构重组 | 已完成（方案改为树状） | `DayScreen.kt:556/752/1072`：树干为日期、课程/待办/备考为主枝，不再分段控件 |
| 工具箱三组 + 教务入口紧凑化 | 已完成 | `CampusToolsScreen.kt:108-166` 学业成绩/校园生活/文档与效率；`:113-128` 教务改为 ToolRow 紧凑行 |
| 添加课程表单化（点空白格预填） | 已完成 | `ScheduleScreen.kt:468-489` 接入 `AddCourseSheet`；`AddCourseSheet.kt:86` |
| 教务失效提示 + 重登直达 | 已完成 | `ScheduleScreen.kt:319-349` 登录过期条 + 「重新登录」跳 `onImport` |

## 剩余缺口（本 Issue 的实际工作项）

- [ ] **1. 版本递增与发布口径统一**：`versionCode 11 → 12`、`versionName 1.0.4 → 1.0.5`，同步 `update.json`（`versionCode`/`versionName`/`apkUrl`/`changelog`）
  - 验收：`update.json` 与 `build.gradle.kts` 版本一致；`apkUrl` 指向真实存在的 v1.0.5 产物，无 404
- [ ] **2. Release 命名去 iOS 化**：新 Release 命名统一为「电院 v1.0.5」，不复用「电院 iOS v1.0.4」式标题
  - 验收：Release 列表新条目不含 "iOS" 字样，正文含更新要点与校验信息
- [ ] **3. `ios/` 停止维护对外明示**：README 增加「平台支持现状」，说明 iOS 端已停止维护、Android 为唯一维护端
  - 验收：README 首屏可见该说明；不影响 Android 构建说明
- [ ] **4. BETA 角标收敛**：四张学业卡（综测/二课/体测/统计）逐卡重复 BETA，改为分组说明统一标注
  - 验收：卡面不再逐张重复角标，分组标题附一行「BETA 标注项为试运行」说明
- [ ] **5. `refactor/stage1-android-only` 处置**：明确合并、弃用或删除，避免分叉继续漂移
  - 验收：该分支或被合入 main，或删除；`.draft/ui-audit/*.png` 与问卷文件迁入 `docs/` 归档或丢弃，二者择一留痕

## 风险与回归清单

1. 数据兼容：`CustomCourse`、`ScheduleAdjustment`、`CampusTodo` 结构不变，旧数据升级后可显示与编辑。
2. 导航栈兼容：`ProfilePage` 已删项由 `sanitizeProfileStack`（`ProfileNavigation.kt:10-16`）过滤，旧持久化键不报错、不白屏。
3. 覆盖升级：不改 `applicationId`（`cn.gxdlxy.classassist`）与 `namespace`（`com.fengkao.timetable`）。
4. 口令兼容：`ScheduleShareCodec.kt` 的 `Lianx校园口令 DDKB1:` 前缀为旧口令导入契约，不可替换。
5. 周历口径：假期与调休仅作参考，不得覆盖教务同步的课程与考试安排。
6. 底栏遮挡：新增二级页继续通过 `onOverlayChange` / `onNestedChange` 收起底栏。
7. 深浅色与皮肤：新增组件统一用主题色，12 套皮肤下对比度正常。

## 本轮不做

- 不改造教务 Cookie 机制，只保留失效提示与重登路径。
- 不做「大一统工具盒」（已确认硬合并会让工具更难找）。
- 不恢复群消息提炼与 AI 设置（已下线）。
- 不改包名与 `applicationId`。
- 不修改 `LICENSE` 上游版权原文。

## 发布建议

剩余 5 项中第 1、2 项为发布阻塞项，第 3、4 项为对外口径项，第 5 项为仓库治理项。建议顺序：1 → 2 → 3/4 → 5，发版前完成 1、2、3。
