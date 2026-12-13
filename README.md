# 📚 卷卷书市 · 二手书交易市场商城系统

> 基于 Spring Boot 3 的二手书交易市场商城系统 —— 《Web框架技术》期末大作业
>
> 一条命令启动、四角色演示、全流程闭环：**商品检索 → 购物车 → 批量结算 → 模拟支付 → 订单履约 → 退货售后 → 财务对账**，
> 并覆盖商家入库、**PDF 图书导入自动上架**、**在线试读**、书评评分、AI 书卷助手等拓展能力。

**能力全景**：商品管理（增删改查+校验）· 定制化检索（成色/价格/分类/排序/分页）· 购物车（本地与服务端双向同步）· 批量结算（防超卖）· 微信风格模拟支付（异步回调验签）· 订单全链路（取消/收货/删除/再来一单）· 退货退款（用户申请 + 财务审核）· 个人中心（资料/密码/地址簿/收藏夹/浏览足迹/站内消息/意见反馈）· 商家工作台（入库/库存/上下架/操作日志/电子书上传）· PDF 导入自动上架（分片上传断点续传 + 元数据自动提取 + 前 20 页在线试读）· 财务流水后台（日流水/排行/雷达图/购买明细/导出）· 书评评分（每本书每人限评一次）· AI 书卷助手（对话找书/图书评价/索引检索）

---

## 一、功能特性总览

### 1.1 交易主线（买家侧）

| 模块 | 功能点 | 入口 |
|------|--------|------|
| 门户与检索 | 首页热销/最新/分类导航；多条件检索（关键字/分类/成色/价格区间/排序/分页） | `/` `/goods/list` |
| 商品详情 | 图文双栏 + 规格表 + 数量步进 + 加购/立即购买 + 图书在线试读入口 | `/goods/{id}` |
| 购物车 | 增删改查/勾选/本地暂存（未登录）→ 登录后双向合并同步；库存上限校验 | `/cart` |
| 批量结算 | 下单地址快选（默认地址自动填入）、后端统一计算金额、条件扣减库存防超卖 | 购物车「去结算」 |
| 模拟支付 | 微信风格支付页（二维码/余额两通道）、支付单状态机、异步回调 HMAC-SHA256 验签 | `/pay` |
| 订单全链路 | 取消订单（回库存）/ 确认收货 / 删除 / 再来一单 / 状态筛选 / 关键词搜索 | `/order/list` |
| 退货售后 | 已收货订单申请退货退款，财务审核流转 | 订单详情「申请退货」 |

### 1.2 个人用户中心

| 模块 | 功能点 | 入口 |
|------|--------|------|
| 资料管理 | 昵称/邮箱/手机编辑、修改密码（BCrypt）、数据概览（订单/收藏/地址计数） | `/user/center` |
| 收货地址簿 | 增删改查、默认地址、最多 20 条 | `/user/address` |
| 商品收藏夹 | 一键收藏/取消（防重复幂等切换）、收藏状态回显、商品失效占位 | `/user/favorite` |
| 浏览足迹 | 商品浏览自动记录（保留 50 条）+ 搜索足迹（保留 10 条，可清空） | `/user/history` |
| 站内消息 | 下单/支付/取消/收货/售后 5 类事件通知 + 未读角标 + 一键已读 | `/user/message` |
| 意见反馈 | 独立反馈表存储：分类提交（功能建议/问题/商品/服务/其他），提交即通知三类管理员，用户仅见本人反馈与审批结果 | `/user/feedback` |
| 反馈审批台（管理端） | ADMIN/MERCHANT/FINANCE 共用：全量反馈、状态/分类/关键字筛选、审批通过/驳回（状态机防重复审批）、操作日志全链路追溯、结果自动通知用户 | `/manage/feedback` |

### 1.3 商家与运营

| 模块 | 功能点 | 入口 |
|------|--------|------|
| 商品管理 | 入库（全字段校验 + 封面上传）、改价改库存、上下架、逻辑删除 | `/merchant` |
| 操作日志 | 入库/修改/库存/上下架全量留痕，可分页追溯 | 商家工作台「操作日志」 |
| 电子书上传 | 商品绑定 PDF/TXT 试读文档（商品级唯一，重复上传即更换） | 商家工作台 |
| **PDF 导入自动上架** | 分片上传（2MB/片，断点续传/取消/配额 2GB）→ 后台解析（书名/作者/出版社/页数/目录/**封面自动提取**）→ 草稿实时保存 → 一键上架自动生成前 20 页在线试读；上传历史/失败重试/二次上架 | `/merchant/import` |
| 财务流水后台 | 日流水曲线、销量排行、平台运营雷达图、用户购买明细、CSV 导出、退货审核 | `/finance` |

### 1.4 拓展能力

| 模块 | 功能点 |
|------|--------|
| 图书在线预览 | PDF.js 本地阅读器：翻页/缩放/进度跳转/目录导航；受控资源库（vault）输出，源文件禁止下载（版权保护） |
| 书评与评分 | 每本书每人限评一次、星级评分、平均分统计、分页加载 |
| AI 书卷助手 | 全站悬浮对话机器人：意图路由（导航/找书/评价）、图书客观评价、图书索引检索 |

---

## 二、技术栈

| 层次 | 技术 | 说明 |
|------|------|------|
| 后端框架 | Spring Boot 3.3.5（Spring MVC + IoC/DI） | 标准启动类 + pom.xml + application.properties |
| 持久层 | MyBatis 3.5.x（Mapper/DAO） | 注解 SQL + XML 动态 SQL 两种映射方式 |
| 数据库 | MySQL 8.x/9.x（默认，**已迁移切换**）/ H2（快速体验） | InnoDB 事务，防超卖依赖行锁与条件更新；**18 张表 + 全量查询索引** |
| 前端 | Thymeleaf 3 + Vue 3（本地 vendor）+ Element Plus（本地 vendor） | 真实浏览器页面；服务端注入 `APP_BOOTSTRAP` 数据 + Vue 模板渲染，前后端与数据库完整联动 |
| PDF 处理 | Apache PDFBox 3.0.3 | 元数据/目录/封面解析、前 20 页试读文档生成 |
| 安全 | BCrypt（spring-security-crypto）+ Session 拦截器 + 限流 + Cookie 安全属性 + 回调验签 | 密码非明文存储，角色权限控制（USER/MERCHANT/ADMIN/FINANCE） |
| 测试 | JUnit 5 + H2 内存库 + Mockito | **15 个测试类 136 个用例全绿** |

**分层架构（严格单向依赖）**：`Controller → Service → Mapper/DAO → MySQL`

---

## 三、环境要求

- **JDK 17+**（本机验证环境：JDK 25 / Maven 3.9.9）
- Maven 3.6+
- MySQL 8.x / 9.x（可选 —— 无 MySQL 可用 H2 模式一键运行）
- 现代浏览器（Chrome / Edge，前端含 PDF.js 与 ES Module）

---

## 四、快速启动

### 方式 A：MySQL（课程标准环境，推荐）

```bash
# 1. 初始化数据库（创建库/表/索引/演示商品）
#    ⚠️ init.sql 含 DROP TABLE，仅限首次初始化，重复执行会清空业务数据！
mysql -u root -p < sql/init.sql

# 2. 配置数据库账号密码（不写入 application.properties，避免明文密码进仓库）
#    复制 application-local.properties.example 为 application-local.properties，
#    填写本机 MySQL 账号密码（该文件已被 .gitignore 忽略）
#    备选：设置环境变量 SPRING_DATASOURCE_USERNAME / SPRING_DATASOURCE_PASSWORD
#          （或 DB_USERNAME / DB_PASSWORD）

# 3. 启动应用（默认 profile 即 MySQL）
mvn spring-boot:run

# 4. 浏览器访问
#    http://localhost:8080
```

### 方式 B：H2 本地快速体验（无需安装 MySQL）

```bash
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=h2"
# 数据持久化在 ./data/bookmarket.mv.db（H2 文件库）
```

### 打包运行

```bash
mvn package -DskipTests
java -jar target/book-market-1.0.0.jar
# H2 模式：java -jar target/book-market-1.0.0.jar --spring.profiles.active=h2
```

### 存量库升级（已有数据库补表/补列）

```bash
# 历史库升级脚本（幂等，个人用户端 8 张表 + 生命周期列）
mysql -u root -p book_market < sql/upgrade-user-center.sql
```

### 数据库迁移状态（2026-12-09）

✅ **迁移已完成**：运行环境已从 H2 切换至本机 MySQL（9.2 实测兼容），`order_info` 新增 `pay_time`/`update_time` 生命周期列、全库 20+ 查询索引已落地（MySQL/H2 两套脚本对齐，H2 旧库启动幂等补齐）。
⚠️ **注意**：H2 历史业务数据**有意不迁移**（两库独立）；数据库账号密码已从 `application.properties` 外置到 `application-local.properties`（git 忽略）或环境变量，详见 `docs/技术文档.md` 第十八章「数据库迁移状态」。

---

## 五、演示账号（密码均为 `123456`）

| 账号 | 角色 | 用途 |
|------|------|------|
| `student` | 普通用户（买家） | 浏览选品、加购、结算、支付、收藏、评价、退货 |
| `merchant` | 商家 | 商品入库、库存管理、上下架、PDF 导入、操作日志 |
| `admin` | 管理员 | 拥有商家全部能力 + 操作任意商家商品 |
| `finance` | 流水管理员 | 流水数据看板、销量排行、运营雷达、退货审核、数据导出 |

> 账号由应用首次启动时自动创建（DataInitializer），密码 BCrypt 加密存储。
> 商家后台：`http://localhost:8080/merchant`（merchant/admin）；财务后台：`http://localhost:8080/finance`（finance）

---

## 六、功能导览（演示路径）

### 6.1 交易主线（买家全流程）

1. **浏览选品** → 首页 / 检索页（按成色、价格区间、分类筛选 + 排序分页）→ 商品详情
2. **加购** → 详情页「加入购物车」（未登录自动暂存 localStorage，登录后自动同步到服务端）
3. **购物车** → 修改数量 / 删除 / 批量勾选 → 填写收货信息（地址簿快选）→ 「去结算」提交订单
4. **支付** → 微信风格支付页 → 模拟支付成功（异步回调验签）→ 订单状态 PAID
5. **订单** → 确认收货 / 取消订单（回库存）/ 再来一单；全程站内消息通知
6. **售后** → 已收货订单可申请退货退款 → finance 账号审核

### 6.2 PDF 图书导入线（商家侧）

1. **进入导入向导** → 商家后台「PDF 导入」（`/merchant/import`，四步引导）
2. **上传** → 选择本地 PDF（2MB 分片上传，支持断点续传/取消，单用户配额 2GB）
3. **解析** → 后台异步解析：书名/作者/出版社/页数/目录/**封面**自动提取
4. **编辑** → 元数据可修改（草稿防抖实时保存）
5. **上架** → 一键上架：创建可售商品 + 自动生成前 20 页在线试读（版权保护）
6. **验证** → 图书列表/详情可检索可购买 → 详情页「立即预览」在线阅读

### 6.3 商家入库与追溯

- 商家工作台录入新书（字段完整校验 + 封面上传）→ 实时库存管理 → 上/下架
- 「操作日志」查看入库/修改/库存/上下架全量留痕

---

## 七、项目结构

```
book-market/
├── pom.xml                         # Maven 工程配置
├── sql/
│   ├── init.sql                    # MySQL 建库建表（18 张表）+ 演示数据（交付物）
│   └── upgrade-user-center.sql     # 存量库升级脚本（幂等补表/补列）
├── docs/
│   └── 技术文档.md                  # 期末大作业技术文档（架构/选型/实现/测试报告）
├── design.md                       # 设计契约（视觉与交互设计规范）
├── README.md
└── src/
    ├── main/java/com/bookmarket/
    │   ├── BookMarketApplication.java   # 启动类（含数据路径锚定）
    │   ├── config/                      # WebMvcConfig / DataInitializer
    │   ├── controller/                  # 18 个控制器（详见第十章接口文档）
    │   ├── service/ + service/impl/     # 业务层（事务边界）
    │   ├── mapper/                      # Mapper/DAO 层（注解 SQL + XML）
    │   ├── entity/                      # 数据库实体
    │   ├── dto/ vo/                     # 表单校验对象（@Valid）/ 视图对象
    │   ├── interceptor/                 # LoginInterceptor（登录 + 角色鉴权）
    │   ├── exception/                   # BizException + GlobalExceptionHandler
    │   └── util/                        # Result / PageResult / PdfTools / GradeUtil
    ├── main/resources/
    │   ├── application.properties       # 主配置（MySQL 默认，含 gzip/限流/会话安全）
    │   ├── application-h2.properties    # H2 快速体验配置
    │   ├── application-local.properties # 本地数据库账密（git 忽略，见 .example 模板）
    │   ├── mapper/BookGoodsMapper.xml   # 动态检索 SQL
    │   ├── sql/schema-h2.sql data-h2.sql
    │   ├── templates/*.html             # 21 个 Thymeleaf 页面（Vue3 挂载点）
    │   └── static/
    │       ├── css/style.css            # 「纸墨书香」设计系统
    │       ├── js/vendor/               # Vue3 / Element Plus / PDF.js（全部本地化，无 CDN）
    │       ├── js/app/                  # 18 个 Vue3 模块（boot/api/store/cart/detail/import/preview/…）
    │       ├── img/covers/              # 封面图
    │       └── pdf/sample-book.pdf      # 演示样书
    └── test/java/com/bookmarket/        # 15 个测试类 136 个用例
```

---

## 八、数据库表清单（18 张）

| 分类 | 表 | 说明 |
|------|----|------|
| 账号与权限 | `sys_user` | 用户（角色 USER/MERCHANT/ADMIN/FINANCE，BCrypt 密码） |
| 商品域 | `book_category` `book_goods` `goods_operate_log` | 分类 / 商品 / 操作日志 |
| 交易域 | `cart_item` `order_info` `order_item` `pay_order` | 购物车 / 订单主表 / 订单明细 / 支付单 |
| 内容域 | `book_review` `ebook_file` `pdf_import_task` | 书评 / 试读文档登记 / PDF 导入任务状态机 |
| 售后域 | `return_order` | 退货退款申请与审核 |
| 个人域 | `user_address` `user_favorite` `browse_history` `search_history` `user_message` `user_feedback` | 地址簿 / 收藏夹 / 浏览足迹 / 搜索足迹 / 站内消息 / 意见反馈 |

---

## 九、运行单元测试

```bash
mvn test
```

测试使用 H2 内存数据库（独立于 MySQL 运行库），**无需安装 MySQL**，15 个测试类 **136 个用例**：

| 测试类 | 用例 | 覆盖范围 |
|--------|------|----------|
| `UserSpaceServiceTest` | 17 | 个人用户端：地址/收藏/足迹/消息/反馈/资料密码 |
| `PdfImportServiceTest` | 14 | PDF 导入全链路：分片/断点/配额/解析/草稿/上架/预览/失败重试 |
| `CartServiceTest` | 11 | 加购/改数量/删除/勾选/本地合并双向同步 + 库存上限 + 数据隔离 |
| `PageRenderTest` | 12 | 关键页面渲染断言（受保护文案） |
| `OrderLifecycleTest` | 9 | 订单生命周期：支付/收货/取消/删除/再来一单 |
| `PayServiceTest` | 9 | 支付单创建/状态机/越权/回调验签 |
| `OrderServiceTest` | 8 | 批量结算/后端算金额/扣库存/事务回滚防超卖 |
| `ReviewServiceTest` + `ReviewApiTest` | 11 | 书评发表/防重复/校验/评分统计/分页/接口链路 |
| `GoodsServiceTest` | 10 | 商品全生命周期 + 字段校验 + 检索/分页 + 归属越权 |
| `StatsServiceTest` | 7 | 流水统计/排行/雷达/购买明细 |
| `EbookServiceTest` | 6 | 试读文档上传/替换/越权 |
| `UserProfileTest` | 6 | 资料与密码 |
| `ReturnServiceTest` | 5 | 退货申请/审核流转 |
| `FinanceApiTest` | 4 | 财务接口链路 |
| `PdfPerfBenchmark` | 1 | PDF 解析性能基准 |

---

## 十、接口文档

### 10.1 通用约定

- **统一响应结构**：`{ "code": 200, "message": "提示语", "data": {...} }`
- **鉴权**：Session Cookie（`BOOKMARKET_SESSION`，http-only / SameSite=Lax / 30 分钟超时）；未登录接口返回 `code=401`
- **角色**：`USER` 普通用户 / `MERCHANT` 商家 / `ADMIN` 管理员 / `FINANCE` 流水管理员；`/merchant/**` 仅商家/管理员，`/finance/**` 仅流水管理员

**状态码对照**：

| code | 含义 | 典型场景 |
|------|------|----------|
| 200 | 成功 | — |
| 400 | 参数/业务错误 | 校验失败、库存不足、重复评价 |
| 401 | 未登录 | 会话过期 |
| 404 | 资源不存在 / 越权 | 查询他人订单（越权统一 404） |
| 405 | 请求方式不支持 | GET 调用 POST 接口 |
| 409 | 重复提交 | 并发下单 / 唯一约束冲突 |
| 500 | 系统繁忙 | 未预期异常 |

### 10.2 认证

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| POST | `/auth/login` | `{username, password}` | 登录（成功后重建会话防会话固定） |
| POST | `/auth/register` | `{username, password, nickname, ...}` | 注册（@Valid 校验） |
| POST | `/auth/logout` | — | 登出（POST 防跨站触发） |

### 10.3 门户与检索

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| GET | `/` | — | 门户首页（热销 + 最新 + 分类） |
| GET | `/goods/list` | `keyword, categoryId, conditionGrade, minPrice, maxPrice, sort, page, pageSize` | 多条件检索（默认每页 8 本） |
| GET | `/goods/{id}` | — | 商品详情（含试读资源信息） |

### 10.4 购物车

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| GET | `/cart` `/cart/api/data` `/cart/api/count` | — | 购物车页 / 数据 / 角标数量 |
| POST | `/cart/api/add` | `{goodsId, count}` | 加购（库存上限校验） |
| POST | `/cart/api/update` | `{id, count}` | 修改数量 |
| POST | `/cart/api/check` | `{id, checked}` | 勾选/取消勾选 |
| POST | `/cart/api/delete` | `{id}` | 删除条目 |
| POST | `/cart/api/merge` | `{items:[{goodsId,count}]}` | 本地暂存合并到服务端（登录后） |

### 10.5 订单与支付

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| POST | `/order/submit` | `{addressId, remark, items}` | 批量结算（金额后端计算、行锁防超卖、幂等防重复提交） |
| GET | `/order/list` `/order/{id}` | `status, keyword, page` | 我的订单（仅本人，服务端分页） |
| POST | `/order/api/cancel` `confirm` `delete` `rebuy` | `{orderId}` | 取消（回库存）/ 确认收货 / 删除 / 再来一单 |
| GET | `/pay` | `orderId` | 微信风格支付页 |
| POST | `/api/pay/create` | `{orderId, channel}` | 创建支付单（二维码/余额通道） |
| GET | `/api/pay/status` | `orderId` | 支付单状态轮询 |
| POST | `/api/pay/confirm` | `{orderId}` | 模拟支付确认（归属校验） |
| POST | `/api/pay/notify` | 回调体 + `X-Pay-Signature` | 模拟异步回调（HMAC-SHA256 验签） |

### 10.6 收藏 / 地址 / 足迹 / 消息 / 反馈

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| GET | `/user/favorite` | — | 收藏夹页 |
| GET | `/user/favorite/api/list` | `page` | 收藏分页（含商品快照，失效占位） |
| GET | `/user/favorite/api/status` | `goodsId` | 收藏状态查询（详情页爱心按钮） |
| POST | `/user/favorite/api/toggle` | `{goodsId}` | 收藏/取消幂等切换，返回 `{favorited}` |
| GET | `/user/address` `/user/address/api/list` | — | 地址簿页 / 列表 |
| POST | `/user/address/api/save` `/delete/{id}` `/default/{id}` | 地址表单 | 保存 / 删除 / 设默认（上限 20 条） |
| GET | `/user/history` `/api/list` `/api/searches` | `page` | 浏览足迹（50 条）/ 搜索足迹（10 条） |
| POST | `/user/history/api/search/delete` `clear` `clear-searches` | `{id}` | 删搜索词 / 清浏览 / 清搜索 |
| GET | `/user/message` `/api/list` `/api/unread-count` | `page, unreadOnly` | 消息列表 / 未读数（导航角标） |
| POST | `/user/message/api/read` `/read-all` | `{id}` | 已读 |
| GET | `/user/feedback` `/api/list` | `page` | 反馈页 / 列表（含回复） |
| POST | `/user/feedback/api/submit` | `{content}` | 提交反馈 |
| GET | `/user/center` | — | 个人中心 |
| POST | `/user/api/profile` `/password` | 资料/密码表单 | 改资料 / 改密码（旧密码校验） |

### 10.7 书评

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| POST | `/review/add` | `{goodsId, rating(1-5), content(5~500字)}` | 发表书评（登录 + 每人每书限一次） |
| GET | `/review/api/list` | `goodsId, page` | 书评分页 |
| GET | `/review/api/stats` | `goodsId` | 评分统计（平均分 + 总数） |
| GET | `/review/api/has-reviewed` | `goodsId` | 我的评价状态 |

### 10.8 商家后台

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| GET | `/merchant` | — | 商家工作台 |
| GET | `/merchant/goods/api/{id}` `/page` | `page, keyword` | 商品详情 / 分页 |
| POST | `/merchant/goods/save` | 商品表单（@Valid 全字段校验） | 新增/编辑 |
| POST | `/merchant/goods/stock` `status` `delete` | `{id, ...}` | 改库存 / 上下架 / 逻辑删除 |
| POST | `/merchant/upload` | 图片文件（≤5MB，jpg/png/gif/webp） | 封面上传 |
| POST | `/merchant/ebook/upload` | PDF/TXT 文件 | 商品试读文档（商品级唯一，重复即更换） |
| GET | `/merchant/logs/api` | `page` | 操作日志分页 |

### 10.9 PDF 导入自动上架

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| GET | `/merchant/import` | — | 导入向导页（上传→解析→编辑→上架） |
| POST | `/merchant/import/upload/init` | `{fileName, fileSize}` | 初始化分片上传（同名同大小自动断点续传） |
| POST | `/merchant/import/upload/chunk` | `uploadId, index, file`（multipart） | 上传分片（2MB/片，幂等可重试） |
| GET | `/merchant/import/upload/progress` | `uploadId` | 上传进度（断点恢复） |
| POST | `/merchant/import/upload/finish` | `{uploadId}` | 合并校验 + 后台异步解析 |
| POST | `/merchant/import/upload/cancel` | `{uploadId}` | 取消上传（清理临时资源） |
| POST | `/merchant/import/draft` | `{taskId, draftJson}` | 编辑草稿实时保存 |
| POST | `/merchant/import/publish` | `{taskId, goods:{...}}` | 一键上架（@Valid 级联校验） |
| GET | `/merchant/import/history` `/task/{taskId}` | `page` | 上传历史 / 任务详情 |
| POST | `/merchant/import/retry` `/relist` | `{taskId}` | 失败重试 / 二次上架 |

### 10.10 在线试读

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| GET | `/preview/{goodsId}` | — | PDF.js 在线阅读页（翻页/缩放/进度/目录） |
| GET | `/ebook/api/info` | `goodsId` | 试读文档元信息 |
| GET | `/ebook/file/{goodsId}` | — | 受控输出试读文档（vault，永不静态映射，源文件版权保护） |

### 10.11 退货售后与财务后台

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| POST | `/api/return/apply` | `{orderId, reason, ...}` | 申请退货（仅本人已收货订单） |
| GET | `/api/return/my` | — | 我的退货单 |
| GET | `/finance` | — | 流水数据看板（仅 FINANCE 角色） |
| GET | `/finance/api/daily` | `start, end` | 日流水曲线 |
| GET | `/finance/api/rank` `/radar` | `start, end` | 销量排行 / 平台运营雷达图 |
| GET | `/finance/api/returns` | `status, page` | 退货单列表 |
| POST | `/finance/api/return/audit` | `{id, pass, remark}` | 退货审核（通过退款/驳回） |
| GET | `/finance/api/purchases/users` `/user/{userId}` | `start, end` | 用户购买明细 |
| GET | `/finance/api/export` `/export/user/{userId}` `/export/users` | `start, end` | CSV 数据导出 |

### 10.12 AI 书卷助手

| 方法 | 路径 | 参数 | 说明 |
|------|------|------|------|
| POST | `/api/ai/chat` | `{message}` | 对话入口（意图路由：导航/找书/评价） |
| GET | `/api/ai/review/{goodsId}` | — | 图书客观评价文案 |
| GET | `/api/ai/search` | `keyword, limit(默认8,上限20)` | 图书索引检索 |

---

## 十一、关键配置项（application.properties）

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `server.port` | `8080` | 服务端口 |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/book_market` | MySQL 连接（含时区/编码参数） |
| `spring.datasource.username/password` | 占位符 | 账密由 `application-local.properties` 或环境变量注入 |
| `book.upload-dir` | `./uploads` | 封面图片上传目录 |
| `book.vault-dir` | `./data/vault` | 受控资源库（完整 PDF / 试读文档，版权保护） |
| `book.upload-extensions` | `jpg,jpeg,png,gif,webp` | 允许的图片扩展名 |
| `spring.servlet.multipart.max-file-size` | `5MB` | 单文件上传上限（PDF 导入走分片通道，最大 500MB） |
| `book.pdf.user-quota-mb` | `2048` | PDF 导入单用户磁盘配额 |
| `book.rate-limit.limit` / `window-seconds` | `20` / `60` | 接口限流（滑动窗口，IP + 接口维度） |
| `book.pay.notify-secret` | 开发默认值 | 支付回调 HMAC-SHA256 密钥（生产用环境变量 `BOOK_PAY_NOTIFY_SECRET`） |
| `book.init-enabled` | `true` | 首次启动自动创建演示账号 |
| `server.servlet.session.*` | `30m / http-only / Lax` | 会话安全（生产 HTTPS 请置 `secure=true`） |

---

## 十二、常见问题排查（FAQ）

**1. 启动报数据库连接失败 / `Access denied for user 'root'@'localhost' (using password: NO)`**
MySQL 没收到密码，通常是 `application-local.properties` 没被加载。按顺序排查：
1. `book-market/application-local.properties` 是否存在且 `spring.datasource.password` 已填写（模板 `application-local.properties.example`）；
2. 该文件必须放在 `book-market/` 目录下（不是工作区根）。配置加载已做 cwd 双兜底（`./book-market/...` 与 `./...`），IDEA 工作目录设在「工作区根」或「book-market」都能找到；
3. MySQL 是否已启动、`book_market` 库是否已创建（执行 `sql/init.sql`，仅限首次！）；
4. 仍不行可设置环境变量 `SPRING_DATASOURCE_PASSWORD`，或改用 H2 模式。

> 若启动日志出现「AI 图书索引初始化失败：无法访问数据库」，真因就是上面的数据库连接问题（提示里会附原始错误）。

**2. 页面按钮点击无反应 / 页面空白 / 收藏等操作"时好时坏"**
多为浏览器缓存了旧版 JS 与新模板混用所致。请 **Ctrl+F5 强制刷新**一次。项目已将静态资源缓存改为协商缓存（no-cache + ETag），正常情况下不会复发；若曾手动改过缓存配置，请恢复 `application.properties` 中 `spring.web.resources.cache.*` 段。

**3. 收藏按钮状态显示不对 / 点了收藏列表里没有**
先确认是否为问题 2 的缓存问题；服务端可通过接口直接验证：登录后访问 `/user/favorite/api/status?goodsId=1`，返回 `{"favorited":true|false}` 即链路正常。收藏切换为幂等设计（重复点击只会在收藏/取消两态间切换）。

**4. PDF 导入失败提示「文件已加密」/「文件已损坏」**
加密 PDF 请先用 PDF 阅读器解除打开密码/权限保护另存后重传；损坏 PDF 请重新导出。解析出的书名/作者为空属正常（原 PDF 未内嵌元数据），在编辑步骤手工补全即可。

**5. PDF 预览/封面图片加载失败（404 或「预览文档不存在」）**
多为启动工作目录不对导致相对路径错位。已内置「启动类数据路径锚定」自动修复（启动日志会打印 `数据路径锚定完成：uploadDir=... vaultDir=...`，可据此核对路径）；IDE 启动请使用 `.vscode/launch.json` 中的启动配置（cwd 已指向 book-market）。

**6. 8080 端口占用**
修改 `application.properties` 中 `server.port`；或先停掉已运行的实例（IDEA 与命令行 `java -jar` 不要同时启动）。

**7. 演示商品不显示**
`sql/init.sql` 中演示商品归属 `merchant_id=2`，请保持演示账号创建顺序（admin=1, merchant=2, student=3），或在商家后台重新入库。

**8. MySQL 与 H2 数据是独立的**
切换 profile 不会同步业务数据；测试（`mvn test`）固定用 H2 内存库，三方隔离互不影响。

**9. 上传 PDF 提示「配额不足」**
单用户磁盘配额默认 2GB（`book.pdf.user-quota-mb`），可在商家后台「上传历史」删除历史任务释放空间，或调大配置项。

---

## 十三、安全加固与稳定性（2026-12-10）

| 类别 | 加固内容 |
|------|----------|
| 支付越权（高危） | `/pay` 与 `/api/pay/**` 纳入登录拦截；`status` / `confirm` / `notify` 全部做订单归属校验（越权返回 404）；`notify` 额外要求 `X-Pay-Signature`（HMAC-SHA256，密钥 `book.pay.notify-secret`） |
| 密钥外置 | 数据库账密移出 `application.properties`，改由 `application-local.properties`（git 忽略）或环境变量注入；提供 `.example` 模板 |
| 会话安全 | 登录成功后销毁旧会话再新建（防会话固定）；登出改为 POST（防跨站 GET 登出）；Cookie 显式 `http-only` / `SameSite=Lax` / 30 分钟超时 |
| 异常处理 | 404（`NoResourceFoundException`）不再被兜底成 500；新增 405 / 参数类型错误 / 数值解析失败 / 唯一约束冲突（409）友好提示；页面型请求统一跳转 `/error-page` 友好错误页 |
| 限流 | 滑动窗口按「真实客户端 IP（支持 X-Forwarded-For）+ 接口」计数，覆盖登录/注册/下单/支付确认/回调/AI 对话/书评；窗口过期 key 定期清扫（防内存泄漏）；阈值可配置（`book.rate-limit.*`） |
| 订单一致性 | 结算前对购物车记录加行锁（`FOR UPDATE`），并发重复提交幂等失败不重复下单；多商品按 ID 升序扣库存避免死锁；订单号随机位扩至 6 位降低唯一索引冲突 |
| 查询性能 | 订单列表明细改为一次批量查询（消除 N+1）；我的订单改为服务端分页（每页 10 单） |
| 入参健壮性 | 退货申请/导入任务 ID 安全解析（非法值返回 400）；AI 对话与检索关键词长度上限；PDF 分片序号上下界 + 单分片大小 + 单用户磁盘配额（`book.pdf.user-quota-mb`）；商品表单 `categoryId` 下限校验（防非法分类 ID 入库） |
| 版权保护 | 完整 PDF 永不对外静态映射（vault 受控输出）；试读文档仅前 20 页；阅读器禁右键/拖拽保存 |
| 配置收敛 | H2 控制台默认关闭；移除无对应 Controller 的 `/user/**` 拦截配置 |

> 回归验证：`mvn test` 15 个测试类 **136 个用例全部通过**（含「越权：他人支付单无权查询/确认/回调」与个人用户端新增用例）。

---

## 十四、文档与交付物

| 交付物 | 路径 | 内容 |
|--------|------|------|
| 技术文档 | `docs/技术文档.md` | 架构设计 / 技术选型 / 模块实现 / 测试报告（共 19 章） |
| 实验报告 | `docs/Web框架技术_期末大作业实验报告.docx` | 课程实验报告 |
| 设计契约 | `design.md` | 视觉与交互设计规范（token / 规则 / 豁免记录） |
| 数据库脚本 | `sql/init.sql` `sql/upgrade-user-center.sql` | 全量初始化 / 存量升级（幂等） |
