-- ============================================================
-- H2 数据库建表脚本（MySQL 兼容模式）
-- 用途：无 MySQL 环境时快速运行系统（profile=h2）与单元测试共用
-- 与 sql/init.sql 表结构保持一致
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    username    VARCHAR(30)  NOT NULL,
    password    VARCHAR(100) NOT NULL,
    nickname    VARCHAR(30)  DEFAULT NULL,
    role        VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status      TINYINT      NOT NULL DEFAULT 1,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_username UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS book_category (
    id   BIGINT      NOT NULL AUTO_INCREMENT,
    name VARCHAR(30) NOT NULL,
    sort INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS book_goods (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    name            VARCHAR(100)  NOT NULL,
    author          VARCHAR(50)   NOT NULL,
    publisher       VARCHAR(100)  NOT NULL,
    price           DECIMAL(10,2) NOT NULL,
    condition_grade VARCHAR(20)   NOT NULL,
    condition_desc  VARCHAR(255)  NOT NULL,
    cover_image     VARCHAR(255)  NOT NULL,
    category_id     BIGINT        NOT NULL,
    stock           INT           NOT NULL DEFAULT 0,
    sales           INT           NOT NULL DEFAULT 0,
    status          TINYINT       NOT NULL DEFAULT 1,
    description     VARCHAR(1000) DEFAULT NULL,
    merchant_id     BIGINT        NOT NULL,
    is_deleted      TINYINT       NOT NULL DEFAULT 0,
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS cart_item (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL,
    goods_id    BIGINT   NOT NULL,
    count       INT      NOT NULL DEFAULT 1,
    checked     TINYINT  NOT NULL DEFAULT 1,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_user_goods UNIQUE (user_id, goods_id)
);

CREATE TABLE IF NOT EXISTS order_info (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    order_no         VARCHAR(32)   NOT NULL,
    user_id          BIGINT        NOT NULL,
    total_amount     DECIMAL(10,2) NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'SUBMITTED',
    receiver_name    VARCHAR(30)   DEFAULT NULL,
    receiver_phone   VARCHAR(20)   DEFAULT NULL,
    receiver_address VARCHAR(200)  DEFAULT NULL,
    pay_time         DATETIME      DEFAULT NULL,
    create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_no UNIQUE (order_no)
);

CREATE TABLE IF NOT EXISTS order_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    order_id    BIGINT        NOT NULL,
    goods_id    BIGINT        NOT NULL,
    goods_name  VARCHAR(100)  NOT NULL,
    cover_image VARCHAR(255)  DEFAULT NULL,
    price       DECIMAL(10,2) NOT NULL,
    count       INT           NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS goods_operate_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    operator_id   BIGINT       NOT NULL,
    operator_name VARCHAR(30)  DEFAULT NULL,
    goods_id      BIGINT       DEFAULT NULL,
    goods_name    VARCHAR(100) DEFAULT NULL,
    action        VARCHAR(30)  NOT NULL,
    detail        VARCHAR(255) DEFAULT NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

-- 书评表（拓展功能：书评与评分，每本书每人限评一次）
CREATE TABLE IF NOT EXISTS book_review (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    goods_id    BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    nickname    VARCHAR(30)  DEFAULT NULL,
    rating      INT          NOT NULL,
    content     VARCHAR(500) NOT NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_review_goods_user UNIQUE (goods_id, user_id)
);

-- 电子书/预览文档资源表（图书预览功能，一商品一文档）
CREATE TABLE IF NOT EXISTS ebook_file (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    goods_id    BIGINT       NOT NULL,
    file_name   VARCHAR(120) NOT NULL,
    file_path   VARCHAR(255) NOT NULL,
    file_type   VARCHAR(10)  NOT NULL,
    file_size   BIGINT       DEFAULT 0,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_ebook_goods UNIQUE (goods_id)
);

-- 支付单表（模拟支付流程，一订单一支付单）
CREATE TABLE IF NOT EXISTS pay_order (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    pay_no       VARCHAR(40)   NOT NULL,
    order_id     BIGINT        NOT NULL,
    order_no     VARCHAR(32)   NOT NULL,
    amount       DECIMAL(10,2) NOT NULL,
    pay_type     VARCHAR(20)   DEFAULT NULL,
    pay_status   VARCHAR(20)   NOT NULL DEFAULT 'UNPAID',
    pay_time     DATETIME      DEFAULT NULL,
    notify_count INT           NOT NULL DEFAULT 0,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_pay_no UNIQUE (pay_no),
    CONSTRAINT uk_pay_order UNIQUE (order_id)
);

-- PDF 导入任务表（PDF 导入自动上架：分片上传状态机 + 解析结果 + 上传历史）
CREATE TABLE IF NOT EXISTS pdf_import_task (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    upload_id     VARCHAR(40)  NOT NULL,
    user_id       BIGINT       NOT NULL,
    file_name     VARCHAR(120) NOT NULL,
    file_size     BIGINT       NOT NULL DEFAULT 0,
    uploaded_size BIGINT       NOT NULL DEFAULT 0,
    status        VARCHAR(20)  NOT NULL DEFAULT 'UPLOADING',
    error_msg     VARCHAR(255) DEFAULT NULL,
    file_path     VARCHAR(255) DEFAULT NULL,
    title         VARCHAR(100) DEFAULT NULL,
    author        VARCHAR(50)  DEFAULT NULL,
    publisher     VARCHAR(100) DEFAULT NULL,
    total_pages   INT          DEFAULT NULL,
    toc_json      VARCHAR(4000) DEFAULT NULL,
    cover_path    VARCHAR(255) DEFAULT NULL,
    draft_json    VARCHAR(4000) DEFAULT NULL,
    goods_id      BIGINT       DEFAULT NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_pdf_upload UNIQUE (upload_id)
);

-- 商品表新增标签 / 销售规则列（PDF 导入上架编辑用，旧库升级幂等加列）
ALTER TABLE book_goods ADD COLUMN IF NOT EXISTS tags VARCHAR(200) DEFAULT NULL;
ALTER TABLE book_goods ADD COLUMN IF NOT EXISTS sale_rule VARCHAR(200) DEFAULT NULL;

-- 导入任务新增预览文档路径列（解析阶段预生成 20 页预览，上架秒级复用，旧库升级幂等加列）
ALTER TABLE pdf_import_task ADD COLUMN IF NOT EXISTS preview_path VARCHAR(255) DEFAULT NULL;

-- 商品表新增 ISBN 列（退货退款流水统计报表展示用，旧库升级幂等加列）
ALTER TABLE book_goods ADD COLUMN IF NOT EXISTS isbn VARCHAR(20) DEFAULT NULL;

-- 退货退款流水表（退货申请 -> 流水管理员审核 -> 自动退款 -> 订单/库存联动）
CREATE TABLE IF NOT EXISTS return_order (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    return_no      VARCHAR(32)   NOT NULL,
    order_id       BIGINT        NOT NULL,
    order_no       VARCHAR(32)   NOT NULL,
    user_id        BIGINT        NOT NULL,
    order_amount   DECIMAL(10,2) NOT NULL,
    reason         VARCHAR(200)  NOT NULL,
    evidence_image VARCHAR(255)  DEFAULT NULL,
    status         VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    audit_by       BIGINT        DEFAULT NULL,
    audit_by_name  VARCHAR(30)   DEFAULT NULL,
    audit_remark   VARCHAR(200)  DEFAULT NULL,
    audit_time     DATETIME      DEFAULT NULL,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_return_no UNIQUE (return_no)
);

-- 订单主表新增支付时间/更新时间列（订单生命周期追溯，旧库升级幂等加列）
ALTER TABLE order_info ADD COLUMN IF NOT EXISTS pay_time DATETIME DEFAULT NULL;
ALTER TABLE order_info ADD COLUMN IF NOT EXISTS update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- ============================================================
-- 性能索引补齐（与 sql/init.sql 索引规范保持一致，幂等创建）
-- 对齐生产级电商查询模式：列表检索 / 排序 / 外键关联 / 状态队列
-- ============================================================

-- 商品表：列表检索（分类+上架+逻辑删除）、热销/最新排序、商家后台
CREATE INDEX IF NOT EXISTS idx_goods_cat    ON book_goods (category_id, is_deleted, status);
CREATE INDEX IF NOT EXISTS idx_goods_hot    ON book_goods (is_deleted, status, sales);
CREATE INDEX IF NOT EXISTS idx_goods_new    ON book_goods (is_deleted, status, create_time);
CREATE INDEX IF NOT EXISTS idx_goods_price  ON book_goods (price);
CREATE INDEX IF NOT EXISTS idx_goods_grade  ON book_goods (condition_grade);
CREATE INDEX IF NOT EXISTS idx_goods_merchant ON book_goods (merchant_id, is_deleted);

-- 订单主表：用户订单列表（按时间倒序）、状态队列（超时关单/后台筛选）
CREATE INDEX IF NOT EXISTS idx_order_user   ON order_info (user_id, create_time);
CREATE INDEX IF NOT EXISTS idx_order_status ON order_info (status, create_time);

-- 订单明细表：按订单聚合明细、按商品聚合销量（统计报表）
CREATE INDEX IF NOT EXISTS idx_item_order   ON order_item (order_id);
CREATE INDEX IF NOT EXISTS idx_item_goods   ON order_item (goods_id);

-- 操作日志表：按商品追溯、按时间浏览（流水看板）
CREATE INDEX IF NOT EXISTS idx_log_goods    ON goods_operate_log (goods_id);
CREATE INDEX IF NOT EXISTS idx_log_operator ON goods_operate_log (operator_id);
CREATE INDEX IF NOT EXISTS idx_log_time     ON goods_operate_log (create_time);

-- 书评表：按用户查评价历史
CREATE INDEX IF NOT EXISTS idx_review_user  ON book_review (user_id);

-- 支付单表：超时关单扫描（未支付单按时间排序）
CREATE INDEX IF NOT EXISTS idx_pay_status   ON pay_order (pay_status, create_time);

-- PDF 导入任务表：导入历史列表（按用户+时间）
CREATE INDEX IF NOT EXISTS idx_pdf_user     ON pdf_import_task (user_id, create_time);

-- 退货流水表：审核队列（按状态+时间）、按订单/用户追溯
CREATE INDEX IF NOT EXISTS idx_return_queue ON return_order (status, create_time);

-- ============================================================
-- 个人用户端功能扩展（个人中心 / 地址簿 / 收藏 / 历史 / 消息 / 反馈）
-- ============================================================

-- 用户表扩展：邮箱、手机（个人资料编辑，旧库升级幂等加列）
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS email VARCHAR(50) DEFAULT NULL;
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS phone VARCHAR(20) DEFAULT NULL;

-- 收货地址簿（用户维护常用地址，下单快速选择）
CREATE TABLE IF NOT EXISTS user_address (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    receiver_name   VARCHAR(30)  NOT NULL,
    receiver_phone  VARCHAR(20)  NOT NULL,
    receiver_address VARCHAR(200) NOT NULL,
    is_default      TINYINT      NOT NULL DEFAULT 0,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_addr_user ON user_address (user_id);

-- 商品收藏夹（每用户每商品一条，唯一约束防重复收藏）
CREATE TABLE IF NOT EXISTS user_favorite (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL,
    goods_id    BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_fav_user_goods UNIQUE (user_id, goods_id)
);
CREATE INDEX IF NOT EXISTS idx_fav_user ON user_favorite (user_id, create_time);

-- 浏览历史（每用户每商品一条，重复浏览只刷新时间，保留最近 50 条）
CREATE TABLE IF NOT EXISTS browse_history (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL,
    goods_id    BIGINT   NOT NULL,
    browse_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_hist_user_goods UNIQUE (user_id, goods_id)
);
CREATE INDEX IF NOT EXISTS idx_hist_user ON browse_history (user_id, browse_time);

-- 搜索历史（每用户每关键词一条，重复搜索只刷新时间，保留最近 10 条）
CREATE TABLE IF NOT EXISTS search_history (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    keyword     VARCHAR(50) NOT NULL,
    search_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_search_user_kw UNIQUE (user_id, keyword)
);
CREATE INDEX IF NOT EXISTS idx_search_user ON search_history (user_id, search_time);

-- 站内消息（下单/支付/取消/售后等业务事件通知，未读角标数据源）
CREATE TABLE IF NOT EXISTS user_message (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    title       VARCHAR(60)  NOT NULL,
    content     VARCHAR(500) NOT NULL,
    type        VARCHAR(20)  NOT NULL DEFAULT 'SYSTEM',
    is_read     TINYINT      NOT NULL DEFAULT 0,
    relate_id   BIGINT       DEFAULT NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_msg_user ON user_message (user_id, is_read, create_time);

-- 意见反馈（独立反馈表：用户提交建议/问题，三类管理员接收并审批）
-- 权限隔离：普通用户仅能查看本人反馈；ADMIN/MERCHANT/FINANCE 可查看全部并审批
-- 状态机：PENDING待审批 → APPROVED审批通过 / REJECTED审批驳回（终态，防重复审批）
CREATE TABLE IF NOT EXISTS user_feedback (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    user_id        BIGINT       NOT NULL,
    category       VARCHAR(20)  NOT NULL DEFAULT 'OTHER',
    content        VARCHAR(500) NOT NULL,
    contact        VARCHAR(50)  DEFAULT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    reply          VARCHAR(500) DEFAULT NULL,
    reply_user_id  BIGINT       DEFAULT NULL,
    reply_user_name VARCHAR(50) DEFAULT NULL,
    reply_time     DATETIME     DEFAULT NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_fb_user ON user_feedback (user_id, create_time);
CREATE INDEX IF NOT EXISTS idx_fb_status ON user_feedback (status, create_time);
-- 存量 H2 旧库幂等补齐新增列（反馈分类 / 回复人 / 回复时间）
ALTER TABLE user_feedback ADD COLUMN IF NOT EXISTS category VARCHAR(20) NOT NULL DEFAULT 'OTHER';
ALTER TABLE user_feedback ADD COLUMN IF NOT EXISTS reply_user_id BIGINT DEFAULT NULL;
ALTER TABLE user_feedback ADD COLUMN IF NOT EXISTS reply_user_name VARCHAR(50) DEFAULT NULL;
ALTER TABLE user_feedback ADD COLUMN IF NOT EXISTS reply_time DATETIME DEFAULT NULL;

-- 反馈审批操作日志（全链路留痕：提交/审批通过/审批驳回均可追溯）
CREATE TABLE IF NOT EXISTS feedback_operate_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    feedback_id   BIGINT       NOT NULL,
    operator_id   BIGINT       DEFAULT NULL,
    operator_name VARCHAR(50)  DEFAULT NULL,
    action        VARCHAR(20)  NOT NULL,
    detail        VARCHAR(500) DEFAULT NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_fb_log_feedback ON feedback_operate_log (feedback_id, create_time);
