# PR：docs: 按当前代码现状校准 v1.0.5 任务文档

> 用途：可直接粘贴到 GitHub / Gitee Pull Request 正文。
> 建议标题：`docs: 按当前代码现状校准 v1.0.5 任务文档`
> 建议分支：`docs/v1.0.5-baseline` → `main`。基线：`main` @ `7bd6163`。

## 背景

`docs/ISSUE-v1.0.5-重构收敛.md` 的上一版写于项目更名前，背景段仍表述「main 停于 v1.0.4、`refactor/stage1-android-only` 未合回」，任务项全部为未勾选状态。实际 `main` 已是 `7bd6163`，四界面收敛的大部分任务已随该提交落地。旧文档若不校准，会把已完成的工作重复排期。

## 本 PR 做了什么

1. 重写 `docs/ISSUE-v1.0.5-重构收敛.md`：新增「现状基线」表（分支、版本号、更新清单、远端状态），新增「已完成项复核」表并附文件与行号证据，任务清单收敛为真正未完成的 5 项。
2. 重写本 PR 描述：删除已失效的「提交建议」（方案 A/B 的提交动作早已完成并推送），改为当前变更说明与验证口径。

## 现状核查依据

- `ProfileNavigation.kt:3-7`：`ProfilePage` 收敛为 8 项，`TOOLS`/`AI`/`INSIGHTS`/`COURSES`/`IMPORT` 均已移除。
- `ProfileScreen.kt:108/127/131`：我的首页三组；`:157` 教务同步作为二级分组。
- `ScheduleScreen.kt:311-316`：课程页顶部双大按钮已降为单图标；`:397-418` 导入/刷新/搜索/回到本周为 34dp 图标组。
- `ScheduleScreen.kt:524-632`：教学周历含每周起止日期、休/班标记、跳周与口径声明。
- `DayScreen.kt:556/752/1072`：日程改为树状结构（日期为树干，课程/待办/备考为主枝）。
- `CampusToolsScreen.kt:108-166`：工具箱三组；`:113-128` 教务入口为紧凑行；`:106` 排序页挂编辑态。
- `ScheduleScreen.kt:468-489`：添加课程接入 `AddCourseSheet`；`:319-349` 教务失效提示与重登直达。
- `build.gradle.kts:19-20`：`versionCode = 11`、`versionName = "1.0.4"`，未递增。

## 本 PR 明确没有改动

- 任何 Kotlin / Swift 业务代码，未改 `versionCode` / `versionName`。
- `update.json`、`applicationId`（`cn.gxdlxy.classassist`）、`namespace`（`com.fengkao.timetable`）。
- `ScheduleShareCodec.kt` 的 `Lianx校园口令 DDKB1:` 兼容前缀。
- `LICENSE` 上游版权原文。

## 验证清单

- [ ] 两份文档中引用的文件与行号与 `main` @ `7bd6163` 一致
- [ ] 文档内相对链接可达，无失效路径
- [ ] `git diff --stat` 仅包含 `docs/` 下两个 Markdown
- [ ] 无源码与构建配置变更，CI 无需触发

## 风险与影响

1. 纯文档变更，不影响构建、安装与已有用户数据。
2. Issue 任务项由 7 项收敛为 5 项，若此前已按旧清单排期，需同步调整优先级。
3. 剩余 5 项中「版本递增与 `update.json` 同步」「Release 命名去 iOS 化」为发布阻塞项，须在 v1.0.5 出厂前完成。

## 后续

发布阻塞项落地后，另开 `release/v1.0.5` 分支承载版本递增与 `update.json` 更新，本 PR 不合入功能改动。
