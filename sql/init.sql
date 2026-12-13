-- ============================================================
-- 二手书交易市场商城系统 · 数据库初始化脚本（MySQL 8.x）
-- 使用方法：mysql -u root -p < sql/init.sql
-- 说明：演示账号（admin/merchant/student）由应用首次启动时自动创建，
--       密码均以 BCrypt 加密形式存储，明文均为 123456。
-- ============================================================

-- 创建数据库
CREATE DATABASE IF NOT EXISTS book_market DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE book_market;

-- ------------------------------------------------------------
-- 1. 用户表：普通用户 / 商家 / 管理员 三种角色
-- ------------------------------------------------------------
DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username    VARCHAR(30)  NOT NULL COMMENT '登录账号',
    password    VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 加密存储，禁止明文）',
    nickname    VARCHAR(30)  DEFAULT NULL COMMENT '昵称',
    email       VARCHAR(50)  DEFAULT NULL COMMENT '邮箱（个人资料）',
    phone       VARCHAR(20)  DEFAULT NULL COMMENT '手机号（个人资料）',
    role        VARCHAR(20)  NOT NULL DEFAULT 'USER' COMMENT '角色：USER普通用户 MERCHANT商家 ADMIN管理员',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1正常 0禁用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE=InnoDB COMMENT='用户表';

-- ------------------------------------------------------------
-- 2. 书籍分类表
-- ------------------------------------------------------------
DROP TABLE IF EXISTS book_category;
CREATE TABLE book_category (
    id   BIGINT      NOT NULL AUTO_INCREMENT COMMENT '分类ID',
    name VARCHAR(30) NOT NULL COMMENT '分类名称',
    sort INT         NOT NULL DEFAULT 0 COMMENT '排序号',
    PRIMARY KEY (id)
) ENGINE=InnoDB COMMENT='书籍分类表';

-- ------------------------------------------------------------
-- 3. 二手书商品表：覆盖名称/作者/出版社/价格/成色/封面等完整字段
-- ------------------------------------------------------------
DROP TABLE IF EXISTS book_goods;
CREATE TABLE book_goods (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '商品ID',
    name            VARCHAR(100)  NOT NULL COMMENT '商品名称（书名）',
    author          VARCHAR(50)   NOT NULL COMMENT '作者',
    publisher       VARCHAR(100)  NOT NULL COMMENT '出版社',
    price           DECIMAL(10,2) NOT NULL COMMENT '售价（后端计算金额基准价）',
    condition_grade VARCHAR(20)   NOT NULL COMMENT '成色等级：NEW全新 LIKE_NEW九成新 GOOD八成新 FAIR七成新及以下',
    condition_desc  VARCHAR(255)  NOT NULL COMMENT '成色描述（划线/笔记/破损等情况）',
    cover_image     VARCHAR(255)  NOT NULL COMMENT '封面图片地址',
    category_id     BIGINT        NOT NULL COMMENT '所属分类ID',
    stock           INT           NOT NULL DEFAULT 0 COMMENT '库存数量',
    sales           INT           NOT NULL DEFAULT 0 COMMENT '销量',
    status          TINYINT       NOT NULL DEFAULT 1 COMMENT '上下架状态：1上架 0下架',
    description     VARCHAR(1000) DEFAULT NULL COMMENT '商品详细描述',
    tags            VARCHAR(200)  DEFAULT NULL COMMENT '商品标签（逗号分隔，PDF导入上架编辑）',
    sale_rule       VARCHAR(200)  DEFAULT NULL COMMENT '销售规则说明（如仅在线试读/电子书虚拟发货）',
    isbn            VARCHAR(20)   DEFAULT NULL COMMENT 'ISBN 图书标准书号（统计报表展示）',
    merchant_id     BIGINT        NOT NULL COMMENT '归属商家（录入人）ID',
    is_deleted      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_goods_cat (category_id, is_deleted, status),
    KEY idx_goods_hot (is_deleted, status, sales),
    KEY idx_goods_new (is_deleted, status, create_time),
    KEY idx_goods_price (price),
    KEY idx_goods_grade (condition_grade),
    KEY idx_goods_merchant (merchant_id, is_deleted)
) ENGINE=InnoDB COMMENT='二手书商品表';

-- ------------------------------------------------------------
-- 4. 购物车表：用户维度隔离，唯一约束防止重复加购
-- ------------------------------------------------------------
DROP TABLE IF EXISTS cart_item;
CREATE TABLE cart_item (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '购物车记录ID',
    user_id     BIGINT   NOT NULL COMMENT '用户ID（数据隔离依据）',
    goods_id    BIGINT   NOT NULL COMMENT '商品ID',
    count       INT      NOT NULL DEFAULT 1 COMMENT '购买数量',
    checked     TINYINT  NOT NULL DEFAULT 1 COMMENT '是否选中：1选中 0未选中（批量结算依据）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_goods (user_id, goods_id)
) ENGINE=InnoDB COMMENT='购物车表';

-- ------------------------------------------------------------
-- 5. 订单主表：金额由后端统一计算
-- ------------------------------------------------------------
DROP TABLE IF EXISTS order_info;
CREATE TABLE order_info (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '订单ID',
    order_no         VARCHAR(32)   NOT NULL COMMENT '订单号（唯一）',
    user_id          BIGINT        NOT NULL COMMENT '下单用户ID',
    total_amount     DECIMAL(10,2) NOT NULL COMMENT '订单总金额（后端计算）',
    status           VARCHAR(20)   NOT NULL DEFAULT 'SUBMITTED' COMMENT '订单状态：SUBMITTED已提交 COMPLETED已完成',
    receiver_name    VARCHAR(30)   DEFAULT NULL COMMENT '收货人',
    receiver_phone   VARCHAR(20)   DEFAULT NULL COMMENT '联系电话',
    receiver_address VARCHAR(200)  DEFAULT NULL COMMENT '收货地址',
    pay_time         DATETIME      DEFAULT NULL COMMENT '支付成功时间（订单生命周期追溯）',
    create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
    update_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_user_time (user_id, create_time),
    KEY idx_order_status (status, create_time)
) ENGINE=InnoDB COMMENT='订单主表';

-- ------------------------------------------------------------
-- 6. 订单明细表：记录商品快照（名称/封面/成交价）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS order_item;
CREATE TABLE order_item (
    id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '明细ID',
    order_id   BIGINT        NOT NULL COMMENT '订单ID',
    goods_id   BIGINT        NOT NULL COMMENT '商品ID',
    goods_name VARCHAR(100)  NOT NULL COMMENT '商品名称（下单时快照）',
    cover_image VARCHAR(255) DEFAULT NULL COMMENT '封面图片（快照）',
    price      DECIMAL(10,2) NOT NULL COMMENT '成交单价（快照）',
    count      INT           NOT NULL COMMENT '购买数量',
    PRIMARY KEY (id),
    KEY idx_order_id (order_id),
    KEY idx_item_goods (goods_id)
) ENGINE=InnoDB COMMENT='订单明细表';

-- ------------------------------------------------------------
-- 7. 商品操作日志表：商家入库/改库存/上下架全量留痕
-- ------------------------------------------------------------
DROP TABLE IF EXISTS goods_operate_log;
CREATE TABLE goods_operate_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    operator_id   BIGINT       NOT NULL COMMENT '操作人ID',
    operator_name VARCHAR(30)  DEFAULT NULL COMMENT '操作人名称',
    goods_id      BIGINT       DEFAULT NULL COMMENT '商品ID',
    goods_name    VARCHAR(100) DEFAULT NULL COMMENT '商品名称（快照）',
    action        VARCHAR(30)  NOT NULL COMMENT '操作类型：CREATE入库 UPDATE修改 STOCK库存 ON_SHELL上架 OFF_SHELL下架 DELETE删除',
    detail        VARCHAR(255) DEFAULT NULL COMMENT '操作详情',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_goods (goods_id),
    KEY idx_operator (operator_id),
    KEY idx_log_time (create_time)
) ENGINE=InnoDB COMMENT='商品操作日志表';

-- ------------------------------------------------------------
-- 8. 书评表（拓展功能：书评与评分）每本书每人限评一次
-- ------------------------------------------------------------
DROP TABLE IF EXISTS book_review;
CREATE TABLE book_review (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '书评ID',
    goods_id    BIGINT       NOT NULL COMMENT '商品ID',
    user_id     BIGINT       NOT NULL COMMENT '评价人ID',
    nickname    VARCHAR(30)  DEFAULT NULL COMMENT '评价人昵称（快照）',
    rating      INT          NOT NULL COMMENT '评分：1~5星',
    content     VARCHAR(500) NOT NULL COMMENT '评价内容：5~500字',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_goods_user (goods_id, user_id),
    KEY idx_review_user (user_id)
) ENGINE=InnoDB COMMENT='书评表';

-- ------------------------------------------------------------
-- 9. 电子书/预览文档资源表（图书预览功能，一商品一文档）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS ebook_file;
CREATE TABLE ebook_file (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '资源ID',
    goods_id    BIGINT       NOT NULL COMMENT '关联商品ID',
    file_name   VARCHAR(120) NOT NULL COMMENT '文件显示名称',
    file_path   VARCHAR(255) NOT NULL COMMENT '文件存储路径',
    file_type   VARCHAR(10)  NOT NULL COMMENT '文件类型：PDF/TXT',
    file_size   BIGINT       DEFAULT 0 COMMENT '文件大小（KB）',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ebook_goods (goods_id)
) ENGINE=InnoDB COMMENT='电子书资源表';

-- ------------------------------------------------------------
-- 10. 支付单表（模拟支付流程，一订单一支付单）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS pay_order;
CREATE TABLE pay_order (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '支付单ID',
    pay_no       VARCHAR(40)   NOT NULL COMMENT '支付单号（模拟第三方交易号）',
    order_id     BIGINT        NOT NULL COMMENT '业务订单ID',
    order_no     VARCHAR(32)   NOT NULL COMMENT '业务订单号',
    amount       DECIMAL(10,2) NOT NULL COMMENT '支付金额',
    pay_type     VARCHAR(20)   DEFAULT NULL COMMENT '支付方式：WECHAT/BALANCE',
    pay_status   VARCHAR(20)   NOT NULL DEFAULT 'UNPAID' COMMENT '支付状态：UNPAID/PAID',
    pay_time     DATETIME      DEFAULT NULL COMMENT '支付成功时间',
    notify_count INT           NOT NULL DEFAULT 0 COMMENT '回调通知次数（重复通知留痕）',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_pay_no (pay_no),
    UNIQUE KEY uk_pay_order (order_id),
    KEY idx_pay_status (pay_status, create_time)
) ENGINE=InnoDB COMMENT='支付单表';

-- ------------------------------------------------------------
-- 11. PDF 导入任务表（PDF 导入自动上架：分片上传状态机 + 解析结果 + 上传历史）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS pdf_import_task;
CREATE TABLE pdf_import_task (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '任务ID',
    upload_id     VARCHAR(40)   NOT NULL COMMENT '分片上传会话ID（断点续传标识）',
    user_id       BIGINT        NOT NULL COMMENT '导入人（商家）ID',
    file_name     VARCHAR(120)  NOT NULL COMMENT '原始文件名',
    file_size     BIGINT        NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    uploaded_size BIGINT        NOT NULL DEFAULT 0 COMMENT '已上传字节数（断点续传进度）',
    status        VARCHAR(20)   NOT NULL DEFAULT 'UPLOADING' COMMENT '状态：UPLOADING上传中 PARSING解析中 PARSED已解析 LISTED已上架 FAILED失败 CANCELLED已取消',
    error_msg     VARCHAR(255)  DEFAULT NULL COMMENT '失败原因（面向用户的中文提示）',
    file_path     VARCHAR(255)  DEFAULT NULL COMMENT '合并后的完整 PDF 存储路径',
    title         VARCHAR(100)  DEFAULT NULL COMMENT '解析出的书名',
    author        VARCHAR(50)   DEFAULT NULL COMMENT '解析出的作者',
    publisher     VARCHAR(100)  DEFAULT NULL COMMENT '解析出的出版社',
    total_pages   INT           DEFAULT NULL COMMENT 'PDF 总页数',
    toc_json      VARCHAR(4000) DEFAULT NULL COMMENT '目录结构 JSON',
    cover_path    VARCHAR(255)  DEFAULT NULL COMMENT '提取的封面图路径',
    preview_path  VARCHAR(255)  DEFAULT NULL COMMENT '解析阶段预生成的20页预览文档路径（上架秒级复用）',
    draft_json    VARCHAR(4000) DEFAULT NULL COMMENT '商品信息草稿 JSON（编辑实时保存）',
    goods_id      BIGINT        DEFAULT NULL COMMENT '上架成功后关联的商品ID',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_pdf_upload (upload_id),
    KEY idx_pdf_user (user_id, create_time)
) ENGINE=InnoDB COMMENT='PDF 导入任务表';

-- ------------------------------------------------------------
-- 12. 退货退款流水表（退货申请 -> 流水管理员审核 -> 自动退款 -> 订单/库存联动）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS return_order;
CREATE TABLE return_order (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '退货单ID',
    return_no      VARCHAR(32)   NOT NULL COMMENT '退货单号（唯一）',
    order_id       BIGINT        NOT NULL COMMENT '原订单ID',
    order_no       VARCHAR(32)   NOT NULL COMMENT '原订单号',
    user_id        BIGINT        NOT NULL COMMENT '申请用户ID',
    order_amount   DECIMAL(10,2) NOT NULL COMMENT '退款金额（订单实付金额）',
    reason         VARCHAR(200)  NOT NULL COMMENT '退货原因',
    evidence_image VARCHAR(255)  DEFAULT NULL COMMENT '退货凭证图片地址',
    status         VARCHAR(20)   NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING待审核 REFUNDED已退款 REJECTED已驳回',
    audit_by       BIGINT        DEFAULT NULL COMMENT '审核人（流水管理员）ID',
    audit_by_name  VARCHAR(30)   DEFAULT NULL COMMENT '审核人名称（快照）',
    audit_remark   VARCHAR(200)  DEFAULT NULL COMMENT '审核备注',
    audit_time     DATETIME      DEFAULT NULL COMMENT '审核时间',
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_return_no (return_no),
    KEY idx_return_order (order_id),
    KEY idx_return_user (user_id),
    KEY idx_return_queue (status, create_time)
) ENGINE=InnoDB COMMENT='退货退款流水表';

-- ------------------------------------------------------------
-- 13. 演示电子书资源（样例 PDF 挂到第 1 本演示书；INSERT IGNORE 幂等）
-- ------------------------------------------------------------
INSERT IGNORE INTO ebook_file (goods_id, file_name, file_path, file_type, file_size)
VALUES (1, '英文书摘样例（4页演示）', '/pdf/sample-book.pdf', 'PDF', 4);

-- ------------------------------------------------------------
-- 14. 初始化书籍分类数据
-- ------------------------------------------------------------
INSERT INTO book_category (id, name, sort) VALUES
(1, '文学小说', 1),
(2, '计算机技术', 2),
(3, '经管励志', 3),
(4, '外语学习', 4),
(5, '教材教辅', 5),
(6, '社科人文', 6);

-- ------------------------------------------------------------
-- 15. 初始化演示商品数据（归属商家 merchant 的ID=2，启动器创建账号后自动对应）
-- ------------------------------------------------------------
INSERT INTO book_goods (name, author, publisher, price, condition_grade, condition_desc, cover_image, category_id, stock, sales, status, description, merchant_id) VALUES
('活着', '余华', '作家出版社', 12.50, 'LIKE_NEW', '九成新，无划线无笔记，仅轻微翻阅痕迹', '/img/covers/cover1.svg', 1, 20, 15, 1, '当代文学经典，讲述人对苦难的承受力。', 2),
('数据结构（C语言版）', '严蔚敏', '清华大学出版社', 25.00, 'GOOD', '八成新，少量铅笔笔记可擦除，书脊完好', '/img/covers/cover2.svg', 2, 15, 32, 1, '计算机专业经典教材，配套严蔚敏数据结构课程。', 2),
('高等数学（第七版·上册）', '同济大学数学系', '高等教育出版社', 18.80, 'GOOD', '八成新，有少量课堂笔记，无缺页', '/img/covers/cover5.svg', 5, 30, 56, 1, '同济高数第七版，考研数学必备教材。', 2),
('经济学原理（微观分册）', '曼昆', '北京大学出版社', 22.00, 'LIKE_NEW', '九成新，几乎全新，无笔记', '/img/covers/cover3.svg', 3, 12, 21, 1, '经济学入门经典教材，案例丰富。', 2),
('新概念英语（第二册）', '亚历山大', '外语教学与研究出版社', 15.00, 'FAIR', '七成新，书角有折痕，部分页面有荧光笔痕迹', '/img/covers/cover4.svg', 4, 25, 40, 1, '经典英语学习教材，听说读写全面提升。', 2),
('三体', '刘慈欣', '重庆出版社', 16.00, 'NEW', '全新未拆封', '/img/covers/cover6.svg', 1, 18, 28, 1, '雨果奖获奖作品，中国科幻里程碑。', 2),
('人类简史', '尤瓦尔·赫拉利', '中信出版社', 28.00, 'LIKE_NEW', '九成新，无划线，仅扉页有签名', '/img/covers/cover7.svg', 6, 10, 18, 1, '从动物到上帝，重新审视人类发展史。', 2),
('Java编程思想（第4版）', 'Bruce Eckel', '机械工业出版社', 45.00, 'GOOD', '八成新，有少量重点标注，光盘未拆', '/img/covers/cover8.svg', 2, 8, 25, 1, 'Java 进阶经典，深入理解面向对象思想。', 2);

-- ------------------------------------------------------------
-- 16. 收货地址簿（个人用户端：常用地址维护，下单快速选择）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS user_address;
CREATE TABLE user_address (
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

-- ------------------------------------------------------------
-- 17. 商品收藏夹（个人用户端：每用户每商品一条）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS user_favorite;
CREATE TABLE user_favorite (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '收藏ID',
    user_id     BIGINT   NOT NULL COMMENT '用户ID',
    goods_id    BIGINT   NOT NULL COMMENT '商品ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_fav_user_goods (user_id, goods_id),
    KEY idx_fav_user (user_id, create_time)
) ENGINE=InnoDB COMMENT='商品收藏夹';

-- ------------------------------------------------------------
-- 18. 浏览历史（个人用户端：重复浏览只刷新时间，保留最近 50 条）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS browse_history;
CREATE TABLE browse_history (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id     BIGINT   NOT NULL COMMENT '用户ID',
    goods_id    BIGINT   NOT NULL COMMENT '商品ID',
    browse_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近浏览时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_hist_user_goods (user_id, goods_id),
    KEY idx_hist_user (user_id, browse_time)
) ENGINE=InnoDB COMMENT='浏览历史';

-- ------------------------------------------------------------
-- 19. 搜索历史（个人用户端：重复搜索只刷新时间，保留最近 10 条）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS search_history;
CREATE TABLE search_history (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id     BIGINT      NOT NULL COMMENT '用户ID',
    keyword     VARCHAR(50) NOT NULL COMMENT '搜索关键词',
    search_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近搜索时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_search_user_kw (user_id, keyword),
    KEY idx_search_user (user_id, search_time)
) ENGINE=InnoDB COMMENT='搜索历史';

-- ------------------------------------------------------------
-- 20. 站内消息（个人用户端：业务事件通知，未读角标数据源）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS user_message;
CREATE TABLE user_message (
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

-- ------------------------------------------------------------
-- 21. 意见反馈（独立反馈表：用户提交建议/问题，三类管理员接收并审批）
--     权限隔离：普通用户仅能查看本人反馈；ADMIN/MERCHANT/FINANCE 可查看全部并审批
--     状态机：PENDING待审批 → APPROVED审批通过 / REJECTED审批驳回（终态，防重复审批）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS user_feedback;
CREATE TABLE user_feedback (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '反馈ID',
    user_id        BIGINT       NOT NULL COMMENT '提交用户ID',
    category       VARCHAR(20)  NOT NULL DEFAULT 'OTHER' COMMENT '分类：SUGGEST功能建议 BUG问题反馈 GOODS商品问题 SERVICE服务体验 OTHER其他',
    content        VARCHAR(500) NOT NULL COMMENT '反馈内容：10~500字',
    contact        VARCHAR(50)  DEFAULT NULL COMMENT '联系方式（选填）',
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING待审批 APPROVED审批通过 REJECTED审批驳回',
    reply          VARCHAR(500) DEFAULT NULL COMMENT '审批意见（通过意见/驳回理由）',
    reply_user_id  BIGINT       DEFAULT NULL COMMENT '审批的管理员ID',
    reply_user_name VARCHAR(50) DEFAULT NULL COMMENT '审批的管理员昵称（冗余快照，便于追溯）',
    reply_time     DATETIME     DEFAULT NULL COMMENT '审批时间',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
    PRIMARY KEY (id),
    KEY idx_fb_user (user_id, create_time),
    KEY idx_fb_status (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='意见反馈（独立反馈表）';

-- ------------------------------------------------------------
-- 21.1 反馈审批操作日志（全链路留痕：提交/审批通过/审批驳回均可追溯）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS feedback_operate_log;
CREATE TABLE feedback_operate_log (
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

-- ============================================================
-- 脚本执行完毕。启动应用后可使用以下演示账号登录（密码均为 123456）：
--   管理员：admin      角色：ADMIN
--   商家：  merchant   角色：MERCHANT
--   学生：  student    角色：USER
-- ============================================================
