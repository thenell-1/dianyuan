# PR：chore: 项目更名为 DianYuan，归档上游资料，补充 v1.0.5 任务文档

> 用途：可直接粘贴到 GitHub Pull Request 正文。标题建议：`chore: 项目更名为 DianYuan，归档上游资料并补充 v1.0.5 任务文档`。建议分支：`chore/rename-to-dianyuan`，目标：`main`。

## 本 PR 做了什么

1. 目录重命名：`Lianx-GXDLXY/` → `DianYuan-Android/`，git 以 rename 形式记录，历史可追溯。
2. 上游资料归档：`Lianx-Campus-CodeWiki.md`、上游 README（v1.7.1）移入 `docs/upstream/`，与项目自身文档分离。
3. 根 `README.md` 重写：项目结构、构建路径、`update.json` 字段（补齐 `giteeApkUrl` / `giteeUrl`）、名称说明、许可段落全部对齐新目录名。
4. `DianYuan-Android/README.md` 新写为本项目模块说明，替代原先的上游 README。
5. `THIRD_PARTY_NOTICES.md` 标题改为「电院 App / 开源许可与致谢」，正文保留上游来源与许可义务表述，并补上游衍生来源链接。
6. CI 同步：`.github/workflows/android-release.yml` 的 `working-directory` 改为 `DianYuan-Android`。
7. 引用路径同步：《电院App-四界面优化方案》《班级工具Web应用-开发方案-草稿》中的目录与文档链接。
8. 新增 `docs/ISSUE-v1.0.5-重构收敛.md`，作为 v1.0.5 的任务与验收基线。

## 本 PR 明确没有改动

- 任何 Kotlin / Swift 业务代码。
- `applicationId`、`namespace`、包名、签名配置、`update.json` 版本号。
- `ScheduleShareCodec.kt` 中的 `Lianx校园口令 DDKB1:` 兼容前缀（旧口令导入依赖它，改了会让老用户口令失效）。
- `LICENSE` 内的上游版权声明原文（MIT 要求保留，不得改动）。

## 验证清单

- [ ] `git status` 中该目录呈现为 rename，逐文件历史仍可 `git log --follow` 追溯
- [ ] 打 `v*` tag 时 CI 能正常在 `DianYuan-Android` 目录下完成构建与发布
- [ ] 本地 `./gradlew :app:testDebugUnitTest` 通过
- [ ] 旧版课表口令仍可导入（`ScheduleShareCodecTest` 覆盖）
- [ ] README 中所有路径点击可达，无失效链接

## 风险与影响

1. 目录改名后，本地脚本、IDE 运行配置、历史笔记里写死 `Lianx-GXDLXY` 的路径需要更新。
2. 包名未变，已安装用户的覆盖升级与本地数据不受影响，无需迁移。
3. 上游许可义务不变：更名只影响本项目自身命名，不改变 `f3ngka0/youwu` 与 Lianx-Campus 的版权与许可声明要求。

## 提交建议

`DianYuan-Android/` 内当前还有一批未提交的重构改动（下线群消息提炼、课程笔记、文档工坊、图片工具、目标成绩，新增 `AddCourseSheet`、`HolidayRemote`），与本 PR 的改名混在同一目录，无法用目录级 `git add` 干净分离。两种做法：

方案 A（推荐，历史清晰）

```bash
# 1. 先把进行中的重构作为独立提交
git add -A DianYuan-Android
git commit -m "refactor(android): 下线群消息提炼与低效工具，收敛为课表/日程/提醒主链路"

# 2. 再单独提交改名与文档
git add -A docs README.md "电院App-四界面优化方案.md" "班级工具Web应用-开发方案-草稿.md" .github/workflows/android-release.yml
git commit -m "chore: 项目更名为 DianYuan，归档上游资料并补充 v1.0.5 任务文档"
git push -u origin chore/rename-to-dianyuan
```

方案 B（一次提交）

```bash
git add -A .
git commit -m "chore: 项目更名为 DianYuan，归档上游资料（含重构中改动）"
```

代价是改名与功能改动混在同一提交，日后回溯不好拆。

注意：git 只有在执行 `git add` 之后才会把目录改名识别为 rename；当前 `git status` 里仍显示为「原目录全部删除 + 新目录全部新增」，这是预期现象，不是数据丢失。
