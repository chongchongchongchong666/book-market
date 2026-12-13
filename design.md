# 卷卷书市 · 设计契约（design.md）

> 依据 Hallmark `gates.md` / `redesign.md` 与 Impeccable `DESIGN.md` 流程固化。
> 品牌轴：**纸墨书香**——暖纸底 + 墨色文字 + 朱赭品牌色（旧书脊·印章红）。
> 多页共享主题/字体/强调色，页与页只差结构；本文件是后续界面改动的唯一口径。

## 一、设计 token（style.css `:root`）

| Token | 值 | 用途 |
|-------|-----|------|
| `--paper` / `--paper-deep` | `#FAF7F2` / `#F3EEE5` | 页面底色 / 次级底 |
| `--card` | `#FFFFFF` | 卡片/浮层底 |
| `--ink` / `--ink-2` / `--ink-3` | `#2B2622` / `#5C5348` / `#736858` | 主文/次文/辅文（ink-3 ≥4.5:1） |
| `--brand` / `--brand-dark` | `#C2542D` / `#A6431F` | 品牌朱赭（图形/主按钮）/ 品牌作文字时用 brand-dark（5.6:1） |
| `--brand-soft` / `--brand-ink` | `#FBEFE9` / `#93330F` | 品牌浅底 / 浅底上文字 |
| `--green` / `--green-soft` | `#2E5E4E` / `#EAF2EE` | 语义：成功/正常 |
| `--gold` / `--gold-soft` / `--gold-ink` | `#B98A2F` / `#FAF2DE` / `#7A5714` | 语义：评分星图形 / 浅底 / 浅底文字 |
| `--danger` / `--danger-soft` | `#C0453B` / `#FBECEA` | 语义：危险/异常 |
| `--radius` / `--radius-lg` | `6px` / `8px` | 全站圆角上限 |
| `--line` / `--line-strong` | `#E9E2D6` / `#D8CEBE` | 发丝线 / 强分隔 |
| 阴影 | 静态面 `none`；`--shadow-sm/md/lg` 仅浮层（toast/弹层/下拉） | Vellum「纸面平、浮层才投影」 |

## 二、规则（gates 落地口径）

1. **对比度 Floor**：文字与背景对比 <4.5:1 不可豁免；品牌浅底用 `--brand-ink`，金色浅底用 `--gold-ink`。
2. **小标签禁大写/拉字距（Floor）**：≤15px 文字禁 `uppercase` / `letter-spacing > .03em`；>15px 标题允许（`.logo .mark` 23px、印章 30px 属品牌豁免）。
3. **机械图标禁用（Floor）**：不使用象形 emoji 作装饰图标（🔍🛒🔔👤📊📚 等）；保留排版字符 ✓ ✕ → ← ▲ ▼ ● 与评分星 ★（功能控件）。
4. **状态 pill 三态（Ink Controls）**：`status-pill` 组件统一全部业务状态——
   `pill--on`（墨底反白，待用户动作）/ `pill--in`（浅绿底，进行中·正常）/ `pill--out`（描边，终止·异常）。
5. **账簿式表格（Vellum day book）**：`.table` 双线表头（3px double）+ 发丝线行（1px）+ 数字列 `class="num"`（tabular-nums 右对齐）+ 行悬停 accent-soft；无斑马纹、无卡片套卡片。
6. **静态面无投影**：卡片/区块不上阴影，层次靠 paper→card 色阶 + 发丝线；投影只给浮层。
7. **圆角预算**：≤6px（`--radius-lg` 8px 仅 hero/大容器）；搜索胶囊 `999px` 为唯一圆形（品牌例外）。
8. **强调色预算（Reflex ≤5%）**：朱赭只用于主按钮、链接 hover、焦点环、区块短竖条（`.bar`）、印章；徽章/边框/大底不用品牌色。
9. **无滚动 reveal**：入场动效只保留首屏一次性 `fade-up`；禁 IntersectionObserver 滚动触发、视差、弹性缓动。
10. **Hero 规则**：首屏「检索即首屏」（搜索框=主操作）；不用 `vh`；1280×800 不滚动可见标题+导语+主操作；导语 ≤80 词；不做「居中标题+导语+双按钮」。
11. **空状态**：`empty-tip` 组件=「发丝线 + 一句事实」，不配图标；文案给下一步指引。

## 三、豁免记录（Reflex gate，pins it）

| 豁免项 | 依据 |
|--------|------|
| 暖纸底 + 衬线标题 + 朱赭（gate 65 "named look"） | 「纸墨书香」是本产品自定品牌轴，redesign.md 规定品牌保留、只去模板 tell |
| 搜索胶囊 999px 圆角 | 全站唯一圆形元素，作品牌例外（Vellum 通用主题的 "no pills" 不适用本品牌） |
| 印章 `.stamp` 大字距 | 30px 标题级 >15px，不触发 gate 67；印章是品牌符号 |
| `--gold` 仅作评分星图形 | 不做文字色（文字用 `--gold-ink`），不占强调色预算 |

## 四、组件口径

- **status-pill**：`<status-pill :status="'PAID'"></status-pill>`，文案可 `text` 覆盖；状态码表见 components.js。
- **empty-tip**：`<empty-tip text="…"></empty-tip>`（icon 参数已废弃，仅兼容旧调用）。
- **表格**：`.table` + 数字列 `class="num"`；订单号用 `.order-no`（tabular-nums）。
- **spec-sheet（Editorial 规格表）**：`.spec-sheet` 4px 重线开节 + `.spec-row` 发丝线键值行 + `.spec-v.num` 数字列；用于商品详情规格区等字段并排展示。
- **index-row（Vellum 索引行）**：`.index-list` 发丝线索引（标题+一行说明+右侧价格），替代首页卡网格破三件套（gate 3/8）；仅首页推荐区使用，检索页保留商品卡网格（目录场景合理）。
- **纸纤维纹理**：body 采用 SVG turbulence 灰噪（opacity .045，240px stitch 平铺），替代规则网点；不再改回几何底纹。
- **按钮**：`btn btn-primary`（朱赭）为唯一强调按钮；同屏主按钮 ≤1 个；`btn-ghost` 次级。

## 五、受保护文案（PageRenderTest 逐字断言，不得改动）

热销推荐 / 最新上架 / 成色 / 价格 / 集成测试用书 / 加入购物车 / 欢迎回来 / 创建账号 /
流水数据看板 / 平台运营雷达图 / 用户购买明细 / PDF 导入自动上架 / 上传 PDF

## 六、2026-12-11 第二轮补充

12. **卡中卡禁令（gate 4 Floor）**：卡内任何「提示块/回复块/图标块」不得带 `background + border-radius` 组合（会被判 nested-cards）——注脚用发丝线或单侧色带（`border-left`），封面图 `border-radius: 0` 平放。
13. **键盘焦点**：全局 `:focus-visible { outline: 2px solid var(--brand); outline-offset: 2px }`；鼠标点击不显（`:focus-visible` 语义）。
14. **响应式（gate 34 无横滚）**：`html,body { overflow-x: clip }`；≤760px 导航搜索**不隐藏**而是独立一行占满；`.nav-links` 区内横滚；卡内表格 `overflow-x:auto` + `min-width:560px`。
15. **输入类控件**：卡内 `.el-input__wrapper` 等 `border-radius:0` + `background:transparent`（发丝线框），避免控件块被计入卡片层级。
16. **硬编码色禁令**：样式只用令牌；唯一例外 = `.pay-header` 的 `#07C160`（微信风格模拟收银台的刻意还原，不改）。

## 七、2026-12-11 第三轮：Hallmark 主题采用（restyle）

**主题**：Hallmark `themes/vellum.md` · **parchment 色系**（关键词含 `bookshop / press / letterpress / manuscript / edition / heritage`，二手书场景最贴）。
**深度**：`restyle`（redesign.md）——保布局/路由/文案/业务，只换视觉系统；受保护文案 12 条由 `PageRenderTest` 断言（12/12 通过）。

| Vellum 原值（oklch） | 换算 sRGB | 映射到 |
|---|---|---|
| paper 94% .024 82 | `#F3EADA` | `--paper` 羊皮纸底 |
| paper-2 90% .032 80 | `#E9DCC7` | `--paper-deep` |
| ink 23% .025 55 | `#261A12` | `--ink` umber 墨 |
| muted 46% .024 64 | `#62554A` | `--ink-3` |
| rule 75% .035 72 | `#BCAB96` | `--line-strong` |
| accent 43% .17 268 | `#2942AB` | `--brand` **ultramarine 唯一颜料** |
| accent-deep 35% .15 268 | `#1B2E87` | `--brand-dark` / `--brand-ink` |
| accent-soft 89% .035 268 | `#D1DBF3` | `--brand-soft` |
| accent-ink 95% .02 82 | `#F5EEE0` | `--brand-on`（颜料底上的文字） |

**随主题变更**：圆角全场 2px（no pills，含搜索框）；静态面无投影；表格表头 `4px double` ink 双线；masthead 下双线；logo 字标改 umber 墨色（masthead 是 ink 不是颜料）；动效保持 Still。
**中文字体映射**：Grenze Gotisch→Noto Serif SC（显示）；Hanken Grotesk→PingFang SC（正文）；标题行高 0.92 对 CJK 过紧，取 1.2。
**语义色例外**：green/gold/danger 保留（业务状态功能色，非装饰）。
**cream-palette 豁免更新**：报警仍出现，但此时纸底即 Vellum 主题材质本身（`material: parchment paper`），属主题声明而非模板反射。

**验收**：六页 `impeccable detect` 每页仅 1 条 cream-palette；`PageRenderTest` 12/12 通过。

## 八、2026-12-11 回滚：Vellum 主题撤销

**用户裁定**：Vellum 群青换装「非常不好」，整体回滚到「纸墨书香」（暖纸 `#FAF7F2` + 白卡 + 朱赭 `#C2542D`）。

- 已撤销：羊皮纸/umber/群青 token、2px 全场圆角、搜索框去胶囊、masthead 双线、logo 改墨色、`--brand-on` 等 Vellum 全部变更
- **保留**：对比度修复（ink-3/brand-ink/gold-ink）、字距清理、emoji 清理、卡中卡扁平化、focus-visible、响应式、硬编码色统一、空状态、表格账簿化、status-pill 三态——这些是「去 AI 味」的硬收益，与主题无关
- 第七节的 Vellum token 映射表**保留存档**，若日后想试可按表回切；当前生效口径以第二/六节为准
- 验收：token 已回 `#FAF7F2 / #C2542D / 6px`，detect 无回归

**验收基线**：六个代表页（/、/goods/list、/order/list、/user/center、/cart、/login）经 `npx impeccable detect` 渲染级扫描，每页仅剩 1 条 `cream-palette`（见豁免记录）。

## 九、2026-12-12 首页改版（试点 · Claude 风格宽松版式）

**背景**：用户反馈界面「单调」，希望达到 Claude 风格的 UI。

**关键判断**：现有配色（`--paper: #FAF7F2` 暖纸底 + `--brand: #C2542D` 赤陶 + 衬线标题）**已与 Claude 色系高度一致**。
单调的根因不在颜色，而在第三/六节的"去 AI 味"减法过头：封面图圆角去掉、静态面无影、
首页推荐区从商品卡网格改成纯文字索引行、圆角压到 6px —— 结果是通篇细线 + 文字，
没有任何有体积的元素。Claude 的克制靠的是**大留白 + 少而大的元素**，而非密集发丝线。

**改动范围**：仅 `index.html` + `style.css` 末尾追加的 `.home-*` 命名空间样式段。
**未改动 `:root` 任何令牌**，其余 23 个页面零影响（试点通过后再决定是否铺开）。

### 9.1 契约条款修订（仅适用于首页 `.home-*` 作用域）

| 原条款 | 首页试点口径 | 说明 |
|--------|-------------|------|
| 6. 静态面无投影 | 首页卡片用极淡阴影 `0 1px 2px rgba(74,56,38,.06)` | Claude 式的"有体积但克制"；非投影堆叠 |
| 7. 圆角预算 ≤6px | 首页 12px（卡片）/ 16px（搜索框、按钮） | 6px 偏硬是"单调"的直接来源之一 |
| 4. 组件口径 index-row | 首页恢复封面卡网格 `.home-grid` / `.home-card` | 封面图是二手书唯一的商品质感来源 |
| 8. 强调色预算 | 首页只落价格数字与主按钮 | 印章、竖条已撤，色彩预算更集中 |

**未修订的条款继续生效**：对比度 Floor（`--ink-3` 等）、机械图标禁用、status-pill 三态、
键盘焦点、响应式无横滚、硬编码色禁令、无滚动 reveal。

### 9.2 首页新增令牌（`.home-*` 命名空间，非全局）

- 容器 `.home-wrap`：1120px（原 `.container` 1180px），两侧留白加大
- `.home-hero`：开放版式，无边框盒子、无印章；标题 40px（原 34px）
- `.home-search`：圆角 16px，聚焦时暖色光晕 `0 0 0 4px var(--brand-soft)`
- `.home-card`：圆角 12px + 极淡阴影；hover 浮起 3px + 封面放大 1.03
- `.home-cover-wrap`：`aspect-ratio: 3/4`，图片加载前即占位（消除 CLS）
- `.home-service`：四条并排圆角卡（14px），替代原发丝线分隔文字条
- 强调色落点：`.home-price`（价格）、`.btn-primary`（主按钮）

### 9.3 验收

- `PageRenderTest` 12/12 通过（受保护文案 `热销推荐` / `最新上架` 等一字未动）
- 页面 HTTP 200，新模板标记 `home-hero` / `home-card` 命中
- 单元测试 130/130 通过

**状态**：试点中。确认全站铺开时，需同步修订第二/六节对应条款，并把 `.home-*` 模式推广到其余页面。

## 十、2026-12-13 全站铺开（首页宽松版式 → 23 个页面）

**用户裁定**：首页 Claude 风格试点通过，要求「全站铺开」，并要求同步准备 TRAE 大赛提交材料。

**铺开策略**：不做逐页重写，而是把首页的「体积感」参数**令牌化上收**到 `:root`，
再由 `.card` / `.goods-card` / `.btn` / `.container` / `.filter-panel` 等基础组件一次性继承，
其余 20+ 页无需改模板即统一观感；页面级只做少量结构微调。

### 10.1 令牌层变更（`style.css` `:root`）

| 令牌 | 原值 | 新值 | 影响面 |
|------|------|------|--------|
| `--radius` | 6px | **12px** | 全站卡片/面板/浮层 |
| `--radius-lg` | 8px | **16px** | 详情面板、认证卡、大容器 |
| `--radius-sm`（新增） | — | 8px | 表单控件、小元素 |
| `--shadow-xs` | none | **0 1px 2px rgba(74,56,38,.05)** | 所有静态卡片获得极淡体积 |
| `--shadow-card`（新增） | — | `0 1px 2px .05 + 0 2px 8px .035` | `.card` / `.goods-card` / `.order-card` / `.filter-panel` |
| `--shadow-card-hover`（新增） | — | `0 10px 28px rgba(74,56,38,.10)` | 卡片悬停浮起 |
| `--el-border-radius-base` | 8px | 10px | Element Plus 按钮/输入框 |

### 10.2 条款修订（取代第二/六节对应条目）

| 原条款 | 现行口径 | 理由 |
|--------|---------|------|
| 6. 静态面无投影 | **静态卡允许极淡投影**（阴影只两档：静置 / 悬停），仍禁止多层阴影堆叠 | 纯发丝线在大面积页面上显得"没有体积"，是"单调"的直接来源 |
| 7. 圆角预算 ≤6px | **12px 常态 / 16px 大容器 / 8px 小控件**；搜索胶囊 999px 仍为唯一圆形 | 与首页试点一致 |
| 8. 强调色预算 | 不变（朱赭只落主按钮、价格、焦点环、链接 hover） | — |
| 组件口径 `index-row` | 不变（首页保留封面卡网格） | — |
| 区块标题 `.section-title .bar` | **全站隐藏竖条**，改「字重 + 留白」建立层级 | 与首页 `.home-section-head` 口径统一 |
| 15. 卡内控件 `border-radius: 0` | **改为 `--radius-sm`(8px) + 发丝线框** | 圆角卡片内的直角控件显得生硬，卡中卡禁令改由"透明底 + 发丝线"满足 |
| 18. masthead 双线 | 导航底边改 **1px 发丝线 + 半透明毛玻璃**（`rgba(255,255,255,.88)` + `backdrop-filter: blur(14px)`） | Claude 式轻盈层级，滚动时内容透出 |

### 10.3 页面级改动清单

| 页面 | 改动 |
|------|------|
| 全部内页 | `.container` 1180→1120px、内边距 24→32px；`.section-head` 上间距 40→48px；`.section-title` 24→26px；页脚上间距 72→88px |
| 商品检索页 | 新增页面标题区「全部商品 / 按成色、价格与分类筛选…」，筛选面板与排序栏去边框改投影，行分隔虚→实 |
| 商品详情页 | 双栏 430px→400px、栅格间距 42→56px、页面上下留白 30→40px；价格区渐变→纯 `--brand-soft` + 12px 圆角；面板去边框 |
| 购物车 | 列表去边框改投影；封面圆角 9→10px；结算栏改半透明毛玻璃 + 12px 圆角 |
| 订单列表 | 订单卡去边框、`head` 背景 `--paper`→`#FFFDFA`、分隔虚线→实线 |
| **登录 / 注册** | 重构为**左右双栏**：左侧品牌叙事（衬线大标题 + 三条产品事实），右侧表单卡；≤900px 隐藏品牌栏 |
| 个人中心 | 统计卡重做：去掉空图标位，改「大数字 + 标签 + 悬停箭头」；6 个用户页重复的 `.us-nav` 内联样式收敛为全局定义 |
| 首页 | 不改结构，仅继承令牌 |

### 10.4 布局修复（本轮实测发现）

1. **页脚不吸底**：登录/注册等短页面在页脚后出现大片纸色空白 → `body` 改 `display:flex; flex-direction:column`，`main{flex:1 0 auto; width:100%}`，`footer{flex-shrink:0}`。
   ⚠️ `width:100%` 不可省：flex item 上的 `margin:0 auto` 会取消交叉轴拉伸，主体会塌成窄条（本轮实测踩中并修复）。
2. **占位封面高度写死**：`user-favorite` / `user-history` 的 `.us-cover-empty` 由 `height:212px` 改 `aspect-ratio:3/4`，与商品卡封面同比。

### 10.5 验收

- 无头 Chrome（1440×1400）逐页截图复核：`/`、`/goods/list`、`/goods/1`、`/login`、`/register`、`/cart`、`/order/list`、`/user/center`、`/merchant`、`/finance` 全部布局正常、无横向滚动、无元素塌陷
- `PageRenderTest` 受保护文案 12 条一字未改
- 全量单元测试通过（数量见测试报告）
- 开发期以 `--spring.thymeleaf.prefix=file:src/main/resources/templates/` 启动，改模板/CSS 刷新即生效
