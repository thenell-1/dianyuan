# DoIt 主题 Code Wiki

> **仓库**：<https://github.com/HEIGE-PCloud/DoIt.git>
> **版本**：主题源码包 v0.2.13（`package.json`），MIT License
> **定位**：一个**简洁、优雅且高效**的 [Hugo](https://gohugo.io/) 静态博客主题，不是独立 Web 应用
> **本文档基于仓库源码梳理生成，梳理基准为仓库 HEAD 快照。**

---

## 目录

1. [项目概览](#1-项目概览)
2. [技术栈与构建环境](#2-技术栈与构建环境)
3. [项目整体架构](#3-项目整体架构)
4. [目录结构](#4-目录结构)
5. [主要模块职责](#5-主要模块职责)
6. [关键模板与文件说明](#6-关键模板与文件说明)
7. [核心渲染数据流](#7-核心渲染数据流)
8. [依赖关系](#8-依赖关系)
9. [运行与构建方式](#9-运行与构建方式)
10. [测试体系](#10-测试体系)
11. [特性矩阵](#11-特性矩阵)
12. [附录：仓库其他资产](#12-附录仓库其他资产)

---

## 1. 项目概览

### 1.1 项目简介

DoIt 是一款 Hugo 博客主题，原型基于 LoveIt / LeaveIt / KeepIt 三个主题演进而来（LoveIt 分支），目标是"功能强大且易于使用"，让创作者专注写作。核心能力：

- **外观**：响应式布局、浅色/深色/黑色三档主题模式、CSS 动画、宽屏适配、PWA 应用支持（Service Worker + 缓存）。
- **内容扩展**：大量自定义 shortcode（提示框、选项卡、数学公式、图表、视频/音乐嵌入、友链、打字动画等）+ Markdown 渲染钩子（render hooks）。
- **交互**：基于 Algolia / Fuse.js / Pagefind 的站内搜索、一键复制代码、图片画廊（lightgallery）、Twemoji、KaTeX 数学、mermaid 流程图、ECharts 可视化、Mapbox 地图、APlayer 音乐。
- **社交与评论**：64 种社交链接、28 种网站分享、12+ 种评论系统（Disqus、Gitalk、Waline、Twikoo、giscus、Artalk、Vssue、Remark42、Utterances、Valine、Commento、Telegram、Facebook）。
- **性能与 SEO**：PageScore 99/100 移动端、JSON-LD SEO Schema、7 种统计（Google Analytics、Fathom、百度统计、Umami、Plausible、Cloudflare、Matomo 等）、搜索引擎验证、Speculation Rules 预加载、全第三方库 CDN 可配置。
- **多语言**：i18n 支持 26 种语言文件（英语/简体中文/法语/德语/俄语等）。

### 1.2 渊源

- 原型：[LoveIt](https://github.com/dillonzq/LoveIt/)（Dillon）→ LeaveIt → KeepIt；
- 维护者：PCloud（HEIGE-PCloud）；
- 要求 Hugo **extended 版本 ≥ 0.146.0**（因此采用 Hugo 新版模板目录命名：`_partials` / `_shortcodes` / `_markup`）。

---

## 2. 技术栈与构建环境

| 类别 | 技术/版本 |
| :--- | :--- |
| 静态站点引擎 | Hugo extended ≥ 0.146.0（`theme.toml` 声明） |
| 模板语言 | Hugo 模板（Go template），新版目录规范 `_partials`/`_shortcodes`/`_markup` |
| CSS | **Tailwind CSS v4**（`@tailwindcss/cli` 4.3.3 编译，类名一律 `tw:` 前缀）+ 传统 SCSS（`style.scss` + partials） |
| JavaScript | TypeScript 单入口 `theme.ts`，由 Hugo 管道 `js.Build`（esbuild）打包为 `js/theme.min.js` |
| 包管理 | npm（package.json + package-lock.json）；Nix 用户可用 `flake.nix` + direnv 一键环境 |
| 测试 | Playwright 1.64（视觉回归，5 种浏览器视口） |
| HTML 校验 | W3C validator（Docker 容器 `ghcr.io/validator/validator`，`npm run validate`） |
| 代码格式 | Prettier（`.prettierrc`） |
| Hugo Modules | `go.mod` 声明模块路径，支持以 Hugo Module 方式引用主题 |

---

## 3. 项目整体架构

DoIt 是典型的 **Hugo 主题三层结构**：模板层（layouts）负责 HTML 生成，资源层（assets）由 Hugo Pipes 在构建期编译打包，配置层（exampleSite 演示 + 用户站点 config）驱动一切开关。

```mermaid
flowchart TB
    subgraph CFG["配置层"]
        EC["exampleSite/config/_default/<br/>hugo.toml · params.toml · menu.*.toml"]
    end

    subgraph L["模板层 layouts/"]
        B["baseof.html 根模板"]
        PG["页面模板<br/>home/page/section/term/taxonomy/404"]
        P["_partials/<br/>function·head·home·plugin·scratch·single"]
        SC["_shortcodes/ 24 个<br/>内容扩展语法"]
        MH["_markup/ 11 个<br/>Markdown 渲染钩子"]
    end

    subgraph A["资源层 assets/ (Hugo Pipes)"]
        TW["css/tailwind.css ─Tailwind CLI─▶ css/main.css"]
        JS["js/theme.ts ─js.Build─▶ js/theme.min.js"]
        JSLIB["js/lib/* + shims/* ─js.Build─▶ 各功能模块"]
        VLIB["lib/ 第三方库 vendored（4900+ 文件）"]
        DATA["data/*.yml CDN·社交·表情映射"]
    end

    subgraph OUT["输出"]
        HTML["静态 HTML / RSS / JSON 索引"]
        SW["sw.js Service Worker（PWA）"]
    end

    CFG --> L
    B --> PG --> P
    PG --> SC
    SC --> P
    MH --> PG
    L --> A
    A --> HTML
    A --> SW
```

**架构要点**：

1. **状态传递用 Hugo `store`/`.Scratch`**：`_partials/init.html` 在页面初始化时读取 CDN 配置（`data/cdn/*.yml` 经 `resources.Get | transform.Unmarshal`），各 partial 通过 scratch 累积样式/脚本依赖，最终在页脚统一输出。
2. **JS 按需打包**：`theme.ts` 是唯一主入口（含搜索、主题切换等所有核心交互），评论系统与图表库各自独立 `js.Build`，仅在对应配置开启时由模板注入。
3. **CDN 双通道**：所有第三方库既可 vendored 本地加载（`assets/lib/`），也可通过 `data/cdn/jsdelivr.yml` 配置远程 CDN 地址，`_partials/assets.html` 用 `cond` 按配置择一。
4. **Tailwind 4 混合体系**：新样式用 `tw:` 前缀 Tailwind 类（入口 `css/tailwind.css` → 编译为 `css/main.css`），历史样式保留 SCSS 结构（`style.scss` + `_core/_page/_partial/_mixin/themes/`）。

---

## 4. 目录结构

```
DoIt/
├── layouts/                    # 模板核心（103 文件）
│   ├── baseof.html             # 根模板（head/meta/SEO + title/content block）
│   ├── home.html / page.html / section.html / term.html / taxonomy.html
│   ├── summary.html / 404.html / robots.txt / sitemap.xml
│   ├── rss.xml / index.rss.xml / index.feed / index.json   # 订阅与搜索索引输出
│   ├── page.md                 # Markdown 页原型
│   ├── posts/single.html       # 博客正文页独立渲染路径
│   ├── _partials/              # 51 个可复用片段（function/head/home/meta/plugin/rss/scratch/single）
│   ├── _shortcodes/            # 24 个 shortcode
│   └── _markup/                # 11 个 Markdown 渲染钩子
├── assets/                     # Hugo Pipes 处理的资源（5014 文件）
│   ├── css/                    # Tailwind 4 入口 + SCSS 体系（46 文件）
│   ├── js/                     # theme.ts 主入口 + lib/（18 个功能模块）+ shims/（10 个）
│   ├── lib/                    # vendored 第三方库（Font Awesome、KaTeX、mermaid…4900+ 文件）
│   ├── data/                   # cdn/jsdelivr.yml、social.yml、emoji/*.yml、polyfill.yml
│   ├── svg/ / images/          # 图标与图片资源
├── i18n/                       # 26 种语言翻译（.toml）
├── static/                     # 原样复制资源（68 文件）
├── archetypes/                 # hugo new 内容原型
├── exampleSite/                # 演示站点（128 文件：config + content + 数据）
├── tests/                      # Playwright 视觉回归测试（visual.spec.ts + 快照）
├── .github/                    # CI 工作流（playwright.yml 等，测试当前在 CI 中停用）
├── package.json / package-lock.json / playwright.config.ts / dependencies.json
├── theme.toml / go.mod / flake.nix / CLAUDE.md / README(.zh-cn).md
└── SECURITY.md / CODE_OF_CONDUCT.md / LICENSE
```

---

## 5. 主要模块职责

### 5.1 layouts 根模板（页面类型入口）

| 模板 | 职责 |
| :--- | :--- |
| `baseof.html` | 根模板：加载 `head/meta.html`、`head/link.html`、`head/seo.html`、`plugin/analytics-plausible.html`，预留 `title`/`content` block，所有页面最终经它串联 |
| `home.html` | 主页：渲染 `home/profile.html` 个人资料卡，`.Content`，并用 `.Paginator.Pages` 逐条渲染博客摘要 |
| `page.html` | 普通单页：设置 `enableTablesort`，正文经 `function/content.html` 增强（Ruby 注音/分数/Font Awesome） |
| `section.html` | 归档页：按 `Paginator.PageGroups` 分组渲染，附带 `recentlyUpdated.html` 与 `paginator.html` |
| `term.html` / `taxonomy.html` | 标签页 / 标签集合页 |
| `summary.html` | 列表项摘要卡：featured image、标题、作者、日期、分类、系列、标签、"阅读更多" |
| `posts/single.html` | 博客文章正文页的独立渲染路径 |
| `404.html` / `robots.txt` / `sitemap.xml` | 404 页 / 爬虫协议 / 站点地图 |
| `rss.xml`、`index.rss.xml`、`index.feed`、`index.json` | RSS 订阅与 JSON 搜索索引输出 |

### 5.2 `_partials/`（51 个片段）

| 子目录/文件 | 职责 |
| :--- | :--- |
| `init.html` | 页面初始化：读取 `data/cdn/*.yml` 等数据并写入 store/scratch，供全模板链使用 |
| `header.html` / `footer.html` | 站点头部导航与页脚（含 Service Worker 注册） |
| `assets.html` | **资源加载中枢**：搜索库、KaTeX/ECharts/PlantUML/WaveDrom、`js/theme.ts | js.Build → js/theme.min.js` 等统一在此按配置注入 |
| `theme.html` / `controls.html` | 主题模式相关与页面控件 |
| `comment.html` | 12+ 种评论系统的条件加载与初始化脚本（各 `js/lib/*.js` 独立 js.Build） |
| `related.html` / `paginator.html` / `recentlyUpdated.html` / `speculationrules.html` | 相关文章 / 分页 / 最近更新 / 预加载规则 |
| `function/`（13 个） | **主题自研模板函数库**（见 6.1） |
| `head/`（meta、link、seo、paginator） | `<head>` 元信息、静态链接资源、JSON-LD SEO、分页 SEO |
| `home/profile.html` | 主页个人资料卡（头像、社交链接、打字动画标语） |
| `plugin/`（15 个） | 第三方能力封装：`icon`（Font Awesome）、`simpleicons`、`fontawesome`、`image`（响应式图片+远程缓存）、`script`/`style`（CDN 注入）、`share`（28 种分享）、`social`、`analytics`/`analytics-plausible`（统计）、`h-card`、`admonitionPre/Post`、`link`、`compatibility` |
| `scratch/`（script、style、configScript、commentScript） | 累积收集页面所需的 JS/CSS/配置，页脚统一输出 |
| `single/`（footer、sponsor、outdatedArticleReminder） | 文章页脚、打赏、过时文章提醒 |
| `rss/item.html` / `meta/author.html` | RSS 条目 / 作者元数据 |

### 5.3 `_shortcodes/`（24 个，内容扩展语法）

| 分组 | shortcode |
| :--- | :--- |
| 提示与样式包装 | `admonition`（提示框：`type/title/open` 参数）、`style`（自定义样式容器）、`tab` / `tabs`（选项卡）、`details` 类交互由 `_partial/_details.scss` 支撑 |
| 媒体嵌入 | `bilibili`（B 站视频）、`aplayer` / `music` / `audio`（APlayer+MetingJS 音乐）、`video` 相关、`image`、`gist` |
| 图表与数学 | `echarts`（交互图表）、`mermaid`（流程图）、`math`（KaTeX/MathJax）、`mapbox`（地图） |
| 链接与卡片 | `link`（富链接卡片）、`friend`（友链）、`person`（作者卡片）、`bluesky` |
| 其他 | `fa-icon`（Font Awesome 扩展语法）、`typeit`（TypeIt 打字动画）、`script`（注入自定义脚本）、`showcase`、`version`（版本提示） |

### 5.4 `_markup/`（11 个 Markdown 渲染钩子）

| 钩子 | 职责 |
| :--- | :--- |
| `render-codeblock.html` 及 `render-codeblock-mermaid/plantuml/wavedrom.html` | 代码块通用渲染 + 三种特殊代码块分别转 mermaid/PlantUML/WaveDrom 图表 |
| `render-link.html` / `render-image.html` | 链接增强（外部链接图标等）与响应式图片+画廊 |
| `render-heading.html` | 标题渲染（锚点、目录联动） |
| `render-blockquote-alert.html` / `render-blockquote-regular.html` | GitHub 风格 alert 引用块与普通引用 |
| `render-passthrough.html` | 数学公式 passthrough（`$...$` / `\(...\)`） |
| `render-table.html` | 表格增强（配合 tablesort） |

### 5.5 assets 资源层

| 模块 | 职责 |
| :--- | :--- |
| `js/theme.ts` | **唯一主入口**：`initSwitchTheme`（浅/深切换）、`initSelectTheme`（三档主题选择 + `auto` 跟随系统）、`initSearch`（按 `window.config.search` 初始化 algolia/fuse/pagefind 三种搜索与移动/桌面 UI）、`loadScript`/`loadPagefind` 动态加载、代码复制、目录等核心交互 |
| `js/lib/*.js`（18 个） | 独立功能模块，按配置由模板 `js.Build` 打包注入：katex、mathjax、echarts、plantuml、wavedrom、twemoji、aplayer，及 12 种评论系统模块（giscus、gitalk、waline、twikoo、artalk、vssue、utterances、valine、remark42 等） |
| `js/shims/*.js`（10 个） | esbuild 导入 shim：将 npm 包名映射到 vendored 库文件 |
| `js/sw.js` | Service Worker（PWA 离线缓存），`head/link.html` 中 js.Build 后注册 |
| `css/tailwind.css` → `css/main.css` | Tailwind 4 入口（`@source/@utility/@theme` 声明与主题色变量）→ CLI 编译输出 |
| `css/style.scss` + `_core/_page/_partial/_mixin/themes/` | 传统 SCSS 体系：按页面（home/archive/single/taxonomy）、组件（header/footer/toc/code/mermaid/echarts…）、混入与配色（syntax 亮暗）组织 |
| `assets/data/*.yml` | `cdn/jsdelivr.yml`（第三方库 CDN 地址索引）、`social.yml`（社交图标）、`emoji/*.yml`（Valine 表情）、`polyfill.yml` |
| `assets/lib/`（4900+ 文件） | vendored 第三方库：Font Awesome、Simple Icons、KaTeX、mermaid、ECharts、autocomplete.js、algoliasearch、fuse.js、lightgallery、sharer.js、TypeIt、cookieconsent、tablesort 等 |

### 5.6 exampleSite、i18n 与配置

| 模块 | 职责 |
| :--- | :--- |
| `exampleSite/config/_default/hugo.toml` | 演示站根配置：`theme = "DoIt"`、`themesDir = "../.."`（相对路径引用主题，也可 Hugo Module 引用） |
| `exampleSite/config/_default/params.toml` | 主题参数全集：`defaultTheme`、Git 仓库、PWA、文章 license、`bundle` 等全部主题开关 |
| `exampleSite/config/_default/menu.zh-cn.toml` | 多语言菜单：posts/tags/categories/series/authors/showcase/documentation/about/github |
| `exampleSite/content/` | 文档站内容源（主题文档、特性演示页），同时是 Playwright 测试的测试数据 |
| `i18n/*.toml`（26 种） | UI 文案翻译，key 按功能命名，Hugo `i18n` 函数调用 |

---

## 6. 关键模板与文件说明

### 6.1 自研模板函数库 `_partials/function/`（13 个）

| 函数文件 | 作用 |
| :--- | :--- |
| `resource.html` | 按路径查找本地/主题资源，供各处加载图片、样式、脚本 |
| `content.html` | 正文增强处理：Ruby 注音、分数、Font Awesome 语法等扩展 Markdown 的模板级解析 |
| `ruby.html` / `fraction.html` | 上标注音 / 分数语法解析（配合 `fa-icon`/数学扩展） |
| `author.html` | 多作者分类解析 |
| `path.html` / `isUrlRemote.html` / `suffixValidation.html` | 路径处理 / 判断远程 URL / 后缀校验 |
| `id.html` / `escape.html` / `checkbox.html` / `convertBoolToNum.html` | 稳定 id 生成 / HTML 转义 / 复选框渲染 / 布尔转换 |

### 6.2 关键 JS 模块

| 文件 | 关键函数 | 位置 |
| :--- | :--- | :--- |
| `theme.ts` | `initSwitchTheme()`：`.theme-switch` 点击在 dark/light 间切换 | `assets/js/theme.ts:47-73` |
| `theme.ts` | `initSelectTheme()`：三档选择器，`auto` 时按 `prefers-color-scheme` | `assets/js/theme.ts:75-111` |
| `theme.ts` | `initSearch()`：读取 `window.config.search`，桌面/移动分支，加载 autocomplete+algolia/fuse/pagefind | `assets/js/theme.ts:117-183` |
| `theme.ts` | `initAutosearch()`：algolia/fuse 搜索结果模板构造 | `assets/js/theme.ts:282-431` |
| `theme.ts` | `loadScript()`（head 注入外部 JS）、`loadPagefind()`（动态 import） | `assets/js/theme.ts:510-535` |

### 6.3 代表性 shortcode 参数示例

| shortcode | 参数 | 说明 |
| :--- | :--- | :--- |
| `admonition` | `type`（info/note/tip/warning…）、`title`、`open`（是否默认展开） | 调用 `plugin/admonitionPre.html` 与 `admonitionPost.html` 包裹内容 |
| `tabs` / `tab` | `name`、`icon`、组内 id | 多选项卡内容切换 |
| `echarts` | 仅内容为 JSON 配置 | 前端 `js/lib/echarts.js` 初始化渲染 |
| `math` | `autoNumber` 等公式编号选项 | KaTeX / MathJax 双后端可配置 |

---

## 7. 核心渲染数据流

### 7.1 页面渲染链路

```mermaid
sequenceDiagram
    participant H as Hugo 构建器
    participant B as baseof.html
    participant I as _partials/init.html
    participant F as function/*.html
    participant PL as plugin/*·scratch/*
    participant A as assets(Hugo Pipes)

    H->>B: 渲染某页面(page.html/section.html…)
    B->>I: 初始化：解包 data/cdn/*.yml CDN 配置
    B->>B: 渲染 head/meta·seo·link
    B->>F: 正文经 function/content.html 增强(Ruby/分数/图标)
    B->>PL: 收集所需样式/脚本到 scratch
    B->>A: assets.html 按需 js.Build/CSS 打包
    B->>PL: footer 输出 scratch 累积脚本 + 注册 SW
    B-->>H: 最终 HTML
```

### 7.2 资源解析决策（CDN 双通道）

```
init.html 解包 cdn 配置（param 指定 jsdelivr / 自定义）
        │
        ▼
assets.html / comment.html：对每个第三方库
   cond(cdn 地址为空 ? resources.Get("lib/...") 本地 vendored : 远程 CDN URL)
        │
        ├── search: autocomplete + algoliasearch / fuse / pagefind
        ├── 数学: katex | mathjax        ├── 图表: echarts | mermaid | plantuml | wavedrom
        ├── 评论: 12 种独立 js.Build     └── 其他: twemoji | lightgallery | sharer | typeit | cookieconsent
        ▼
scratch/script.html + scratch/style.html 统一在页脚输出
```

---

## 8. 依赖关系

### 8.1 内部依赖（模板 ↔ 资源）

```mermaid
flowchart LR
    B[baseof.html] --> init[init.html]
    B --> head[head/*] --> assets[assets.html]
    B --> pages[home/page/section/…]
    pages --> fn[function/*]
    pages --> shortcodes[_shortcodes/*]
    shortcodes --> plugin[plugin/*]
    pages --> scratch[scratch/*]
    assets --> js[assets/js/theme.ts + lib/*]
    js --> shims[shims → assets/lib vendored]
    assets --> data[data/cdn·social·emoji .yml]
```

- `_shortcodes` 是 `plugin/admonitionPre/Post`、`plugin/icon` 等片段的消费者；
- `scratch/*` 是唯一的"收集-输出"汇聚点，模板间不直接互相输出脚本；
- `shims/*.js` 只服务 `js.Build` 打包，把 npm 包名重定向到 `assets/lib/` 本地文件。

### 8.2 外部依赖

| 依赖 | 用途 | 引入方式 |
| :--- | :--- | :--- |
| Hugo extended ≥ 0.146.0 | 站点引擎 | 用户环境 |
| Tailwind CSS v4 (`@tailwindcss/cli`) | CSS 编译 | npm devDependency |
| Playwright | 视觉回归测试 | npm devDependency |
| atomic-algolia | Algolia 索引上传（`npm run algolia`） | npm dependency |
| Font Awesome / Simple Icons / KaTeX / mermaid / ECharts / Mapbox GL / APlayer / MetingJS / lightgallery / sharer.js / TypeIt / cookieconsent / tablesort / autocomplete / algoliasearch / fuse.js / twemoji / object-fit-images | 前端功能库 | vendored（assets/lib）或 CDN（data/cdn/jsdelivr.yml），由 `dependencies.json` 记录映射 |
| 12 种评论系统 JS | 评论功能 | 同上，按用户配置按需加载 |

---

## 9. 运行与构建方式

### 9.1 环境准备

1. 安装 **Hugo extended ≥ 0.146.0**；
2. Node.js（npm scripts 与 Tailwind CLI）；
3. Nix 用户：`flake.nix` + direnv 自动配齐环境。

### 9.2 常用命令（`package.json` scripts）

```bash
# 开发：并发启动 Hugo server + Tailwind watch
npm run dev

# 仅启动 Hugo 演示站（等价于 hugo server --source=exampleSite）
npm run server

# 生产构建（hugo --minify --source=exampleSite --themesDir ../.. --gc）
npm run build

# 构建含草稿的预览版
npm run build:preview

# 仅 Tailwind watch（tailwind.css → main.css）
npm run server:tailwind

# 手动编译 Tailwind 产物
npm run build:tailwind

# 上传 Algolia 索引
npm run algolia

# 代码格式化（Prettier）
npm run format

# W3C HTML 校验（需 Docker）
npm run validate

# 视觉回归测试（需本地 Hugo server 运行）
npx playwright test
```

### 9.3 作为主题使用（用户站点）

```bash
# 方式一：git submodule（官方推荐，便于更新）
git submodule add https://github.com/HEIGE-PCloud/DoIt.git themes/DoIt
git submodule update --remote --merge

# 方式二：Hugo Module（仓库 go.mod 已支持）
```

随后在站点 `hugo.toml` 中设置 `theme = "DoIt"`，从 LoveIt 迁移仅需改这一行，新功能参数见 `exampleSite/config/_default/params.toml`。

---

## 10. 测试体系

| 层级 | 工具 | 覆盖内容 |
| :--- | :--- | :--- |
| 视觉回归 | Playwright（`playwright.config.ts`，testDir `./tests`） | 覆盖 `/tags`、`/categories`、`/series`、`/authors`、`/showcase`、`/about` 及各 shortcode 演示页；浏览器矩阵：Chromium / Firefox / WebKit / Mobile Chrome / Mobile Safari，`toHaveScreenshot` 跨浏览器截图对比，快照存于 `tests/visual.spec.ts-snapshots/` |
| 测试基线 | Playwright webServer 自动启动 Hugo dev server（`http://127.0.0.1:1313`） | 以演示站为被测对象 |
| HTML 校验 | W3C validator（Docker） | `npm run validate` 对构建产物全量校验 |
| CI 现状 | `.github/workflows/playwright.yml` | 视觉测试**当前在 CI 中停用**（`if: false`），需本地手动运行 |

---

## 11. 特性矩阵

| 维度 | 能力 |
| :--- | :--- |
| 主题模式 | 浅色 / 深色 / 黑色三档 + 跟随系统（`auto`） |
| 搜索 | Algolia、Fuse.js（本地 JSON 索引）、Pagefind 三选一 |
| 统计 | Google Analytics、Fathom、百度统计、Umami、Plausible、Cloudflare、Matomo、Splitbee |
| 评论 | Disqus、Gitalk、Valine、Waline、Twikoo、giscus、Artalk、Vssue、Remark42、Utterances、Commento、Telegram、Facebook |
| 数学 | KaTeX / MathJax 双后端 |
| 图表 | mermaid、ECharts、PlantUML、WaveDrom |
| 媒体 | Bilibili、APlayer+MetingJS、bluesky、gist |
| 分享 | 28 种（Sharer.js） |
| 社交 | 64 种链接（Font Awesome + Simple Icons） |
| SEO | JSON-LD Schema、站点验证、多语言 hreflang |
| PWA | Service Worker（sw.js）+ 离线缓存 |
| 性能 | Speculation Rules 预加载、按需 js.Build、第三方库 CDN 化 |
| 多语言 | 26 种 UI 语言 |

---

## 12. 附录：仓库其他资产

| 路径 | 内容 |
| :--- | :--- |
| `dependencies.json` | vendored 库 → npm/远程来源映射清单（前端供应链审计依据） |
| `assets/data/cdn/jsdelivr.yml` | 全部第三方库的 jsDelivr CDN 地址索引 |
| `assets/data/emoji/*.yml` | Valine 评论表情包映射（apple/facebook/google/twitter） |
| `archetypes/` | `hugo new` 内容原型 |
| `static/` | 原样输出资源 |
| `flake.nix` / `.envrc` | Nix 开发环境与 direnv 集成 |
| `CLAUDE.md` | 面向 AI 编码助手的仓库约定（命令、目录布局、Tailwind `tw:` 前缀规则、测试说明） |
| `SECURITY.md` / `CODE_OF_CONDUCT.md` | 安全披露与社区行为准则 |
| `theme.toml` | Hugo 官方主题市场元数据 |
