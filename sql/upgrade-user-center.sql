-- ============================================================
-- 个人用户端功能扩展 · 存量库增量升级脚本（MySQL 8.x）
-- 适用：已按 sql/init.sql 建库、无法重建的存量 book_market 库
-- 全新安装请直接执行 sql/init.sql（无需本脚本）
-- 用法：mysql -u root -p book_market < sql/upgrade-user-center.sql
-- ============================================================

-- 1. sys_user 扩展：邮箱、手机（个人资料编辑）
ALTER TABLE sys_user ADD COLUMN email VARCHAR(50) DEFAULT NULL COMMENT '邮箱（个人资料）';
ALTER TABLE sys_user ADD COLUMN phone VARCHAR(20) DEFAULT NULL COMMENT '手机号（个人资料）';

-- 2. 收货地址簿
CREATE TABLE IF NOT EXISTS user_address (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '地址ID',
    user_id          BIGINT       NOT NULL COMMENT '归属用户ID（数据隔离依据）',
    receiver_name    VARCHAR(30)  NOT NULL COMMENT '收货人',
    receiver_phone   VARCHAR(20)  NOT NULL COMMENT '联系电话',
    receiver_address VARCHAR(200) NOT NULL COMMENT '收货地址',
    is_default       TINYINT      NOT NULL DEFAULT 0 COMMENT '默认地址：1是 0否',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_addr_user (user_id)
) ENGINE=InnoDB COMMENT='收货地址簿';

-- 3. 商品收藏夹
CREATE TABLE IF NOT EXISTS user_favorite (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '收藏ID',
    user_id     BIGINT   NOT NULL COMMENT '用户ID',
    goods_id    BIGINT   NOT NULL COMMENT '商品ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_fav_user_goods (user_id, goods_id),
    KEY idx_fav_user (user_id, create_time)
) ENGINE=InnoDB COMMENT='商品收藏夹';

-- 4. 浏览历史
CREATE TABLE IF NOT EXISTS browse_history (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id     BIGINT   NOT NULL COMMENT '用户ID',
    goods_id    BIGINT   NOT NULL COMMENT '商品ID',
    browse_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近浏览时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_hist_user_goods (user_id, goods_id),
    KEY idx_hist_user (user_id, browse_time)
) ENGINE=InnoDB COMMENT='浏览历史';

-- 5. 搜索历史
CREATE TABLE IF NOT EXISTS search_history (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id     BIGINT      NOT NULL COMMENT '用户ID',
    keyword     VARCHAR(50) NOT NULL COMMENT '搜索关键词',
    search_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近搜索时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_search_user_kw (user_id, keyword),
    KEY idx_search_user (user_id, search_time)
) ENGINE=InnoDB COMMENT='搜索历史';

-- 6. 站内消息
CREATE TABLE IF NOT EXISTS user_message (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '消息ID',
    user_id     BIGINT       NOT NULL COMMENT '接收用户ID',
    title       VARCHAR(60)  NOT NULL COMMENT '消息标题',
    content     VARCHAR(500) NOT NULL COMMENT '消息内容',
    type        VARCHAR(20)  NOT NULL DEFAULT 'SYSTEM' COMMENT '类型：ORDER订单 PAY支付 RETURN售后 SYSTEM系统',
    is_read     TINYINT      NOT NULL DEFAULT 0 COMMENT '已读：1是 0否',
    relate_id   BIGINT       DEFAULT NULL COMMENT '关联业务ID（订单ID等）',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
    PRIMARY KEY (id),
    KEY idx_msg_user (user_id, is_read, create_time)
) ENGINE=InnoDB COMMENT='站内消息';

-- 7. 意见反馈（独立反馈表：三类管理员接收，用户仅见本人）
CREATE TABLE IF NOT EXISTS user_feedback (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '反馈ID',
    user_id        BIGINT       NOT NULL COMMENT '提交用户ID',
    category       VARCHAR(20)  NOT NULL DEFAULT 'OTHER' COMMENT '分类：SUGGEST功能建议 BUG问题反馈 GOODS商品问题 SERVICE服务体验 OTHER其他',
    content        VARCHAR(500) NOT NULL COMMENT '反馈内容：10~500字',
    contact        VARCHAR(50)  DEFAULT NULL COMMENT '联系方式（选填）',
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING待处理 REPLIED已回复',
    reply          VARCHAR(500) DEFAULT NULL COMMENT '管理员回复',
    reply_user_id  BIGINT       DEFAULT NULL COMMENT '回复的管理员ID',
    reply_user_name VARCHAR(50) DEFAULT NULL COMMENT '回复的管理员昵称（冗余快照）',
    reply_time     DATETIME     DEFAULT NULL COMMENT '回复时间',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
    PRIMARY KEY (id),
    KEY idx_fb_user (user_id, create_time),
    KEY idx_fb_status (status, create_time)
) ENGINE=InnoDB COMMENT='意见反馈（独立反馈表）';

-- 7.1 存量库幂等补齐 user_feedback 新增列（MySQL 不支持 ADD COLUMN IF NOT EXISTS，
--     通过 information_schema 判断后动态执行，重复执行安全）
SET @has := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_feedback' AND COLUMN_NAME = 'category');
SET @ddl := IF(@has = 0,
    'ALTER TABLE user_feedback ADD COLUMN category VARCHAR(20) NOT NULL DEFAULT ''OTHER'' COMMENT ''分类：SUGGEST/BUG/GOODS/SERVICE/OTHER''',
    'SELECT 1');
PREPARE s1 FROM @ddl; EXECUTE s1; DEALLOCATE PREPARE s1;

SET @has := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_feedback' AND COLUMN_NAME = 'reply_user_id');
SET @ddl := IF(@has = 0,
    'ALTER TABLE user_feedback ADD COLUMN reply_user_id BIGINT DEFAULT NULL COMMENT ''回复的管理员ID''',
    'SELECT 1');
PREPARE s2 FROM @ddl; EXECUTE s2; DEALLOCATE PREPARE s2;

SET @has := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_feedback' AND COLUMN_NAME = 'reply_user_name');
SET @ddl := IF(@has = 0,
    'ALTER TABLE user_feedback ADD COLUMN reply_user_name VARCHAR(50) DEFAULT NULL COMMENT ''回复的管理员昵称（冗余快照）''',
    'SELECT 1');
PREPARE s3 FROM @ddl; EXECUTE s3; DEALLOCATE PREPARE s3;

SET @has := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_feedback' AND COLUMN_NAME = 'reply_time');
SET @ddl := IF(@has = 0,
    'ALTER TABLE user_feedback ADD COLUMN reply_time DATETIME DEFAULT NULL COMMENT ''回复时间''',
    'SELECT 1');
PREPARE s4 FROM @ddl; EXECUTE s4; DEALLOCATE PREPARE s4;

-- 7.2 反馈审批操作日志（全链路留痕：提交/审批通过/审批驳回均可追溯）
CREATE TABLE IF NOT EXISTS feedback_operate_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    feedback_id   BIGINT       NOT NULL COMMENT '反馈ID',
    operator_id   BIGINT       DEFAULT NULL COMMENT '操作人ID（提交时为用户，审批时为管理员）',
    operator_name VARCHAR(50)  DEFAULT NULL COMMENT '操作人昵称（冗余快照）',
    action        VARCHAR(20)  NOT NULL COMMENT '操作：SUBMIT提交 APPROVE审批通过 REJECT审批驳回',
    detail        VARCHAR(500) DEFAULT NULL COMMENT '操作详情（审批意见/驳回理由）',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_fb_log_feedback (feedback_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='反馈审批操作日志';

-- 7.3 存量库统一表字符集为 utf8mb4（防中文/emoji 写入变问号乱码）
ALTER TABLE user_feedback CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
