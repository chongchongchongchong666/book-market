-- ============================================================
-- H2 演示数据脚本（分类 + 演示商品）· 幂等设计
-- 说明：H2 文件库重启时脚本会重复执行，因此：
--   1) 分类使用 MERGE ... KEY(id) 幂等写入
--   2) 商品仅在表为空时插入（防止重复堆积）
-- 演示账号由 DataInitializer 启动时自动创建（admin/merchant/student）
-- ============================================================

-- 分类数据（MERGE 幂等：存在则更新，不存在则插入）
MERGE INTO book_category (id, name, sort) KEY(id) VALUES (1, '文学小说', 1);
MERGE INTO book_category (id, name, sort) KEY(id) VALUES (2, '计算机技术', 2);
MERGE INTO book_category (id, name, sort) KEY(id) VALUES (3, '经管励志', 3);
MERGE INTO book_category (id, name, sort) KEY(id) VALUES (4, '外语学习', 4);
MERGE INTO book_category (id, name, sort) KEY(id) VALUES (5, '教材教辅', 5);
MERGE INTO book_category (id, name, sort) KEY(id) VALUES (6, '社科人文', 6);

-- 演示商品（仅当商品表为空时初始化，归属 merchant_id=2）
INSERT INTO book_goods (name, author, publisher, price, condition_grade, condition_desc, cover_image, category_id, stock, sales, status, description, merchant_id)
SELECT * FROM (
    SELECT '活着' AS name, '余华' AS author, '作家出版社' AS publisher, 12.50 AS price, 'LIKE_NEW' AS condition_grade, '九成新，无划线无笔记，仅轻微翻阅痕迹' AS condition_desc, '/img/covers/cover1.svg' AS cover_image, 1 AS category_id, 20 AS stock, 15 AS sales, 1 AS status, '当代文学经典，讲述人对苦难的承受力。' AS description, 2 AS merchant_id
    UNION ALL SELECT '数据结构（C语言版）', '严蔚敏', '清华大学出版社', 25.00, 'GOOD', '八成新，少量铅笔笔记可擦除，书脊完好', '/img/covers/cover2.svg', 2, 15, 32, 1, '计算机专业经典教材。', 2
    UNION ALL SELECT '高等数学（第七版·上册）', '同济大学数学系', '高等教育出版社', 18.80, 'GOOD', '八成新，有少量课堂笔记，无缺页', '/img/covers/cover5.svg', 5, 30, 56, 1, '同济高数第七版，考研数学必备教材。', 2
    UNION ALL SELECT '经济学原理（微观分册）', '曼昆', '北京大学出版社', 22.00, 'LIKE_NEW', '九成新，几乎全新，无笔记', '/img/covers/cover3.svg', 3, 12, 21, 1, '经济学入门经典教材。', 2
    UNION ALL SELECT '新概念英语（第二册）', '亚历山大', '外语教学与研究出版社', 15.00, 'FAIR', '七成新，书角有折痕，部分页面有荧光笔痕迹', '/img/covers/cover4.svg', 4, 25, 40, 1, '经典英语学习教材。', 2
    UNION ALL SELECT '三体', '刘慈欣', '重庆出版社', 16.00, 'NEW', '全新未拆封', '/img/covers/cover6.svg', 1, 18, 28, 1, '雨果奖获奖作品，中国科幻里程碑。', 2
    UNION ALL SELECT '人类简史', '尤瓦尔·赫拉利', '中信出版社', 28.00, 'LIKE_NEW', '九成新，无划线，仅扉页有签名', '/img/covers/cover7.svg', 6, 10, 18, 1, '重新审视人类发展史。', 2
    UNION ALL SELECT 'Java编程思想（第4版）', 'Bruce Eckel', '机械工业出版社', 45.00, 'GOOD', '八成新，有少量重点标注，光盘未拆', '/img/covers/cover8.svg', 2, 8, 25, 1, 'Java 进阶经典。', 2
) AS demo
WHERE NOT EXISTS (SELECT 1 FROM book_goods LIMIT 1);

-- 演示电子书资源（MERGE 幂等：样例 PDF 挂到第 1 本演示书）
MERGE INTO ebook_file (goods_id, file_name, file_path, file_type, file_size)
KEY(goods_id) VALUES (1, '英文书摘样例（4页演示）', '/pdf/sample-book.pdf', 'PDF', 4);
