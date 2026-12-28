-- ============================================================
-- 知阅图书借阅管理系统 - 初始化测试数据
-- 演示账号：
--   管理员  admin  / admin123
--   读者    reader / 123456   （林小阅）
--   读者    chenxi / 123456   （陈曦）
--   读者    zhouyu / 123456   （周予，已禁用，用于演示禁用账号无法登录）
-- ============================================================

USE library24103245;

-- 1. 用户（密码均为 BCrypt 密文）
INSERT INTO sys_user (id, username, password, real_name, phone, email, role, status, avatar, created_at, updated_at) VALUES
(1, 'admin',  '$2a$10$oIYZ7crr7DbVYeM.80/8/etzA384u4gIOQMUsczyU9dvRnOe9DIwy', '余融斌', '13800138000', 'admin@zhiyue.edu.cn', 'ADMIN', 1, NULL, DATE_SUB(NOW(), INTERVAL 180 DAY), NOW()),
(2, 'reader', '$2a$10$5TKJrAGpOe2MUMhuQ7FhGOoxFUvKr5wNoVf9HX/p1/j/xeeDTPsNW', '林小阅', '13900139001', 'reader@zhiyue.edu.cn', 'READER', 1, NULL, DATE_SUB(NOW(), INTERVAL 120 DAY), NOW()),
(3, 'chenxi', '$2a$10$5TKJrAGpOe2MUMhuQ7FhGOoxFUvKr5wNoVf9HX/p1/j/xeeDTPsNW', '陈曦', '13900139002', 'chenxi@zhiyue.edu.cn', 'READER', 1, NULL, DATE_SUB(NOW(), INTERVAL 90 DAY), NOW()),
(4, 'zhouyu', '$2a$10$5TKJrAGpOe2MUMhuQ7FhGOoxFUvKr5wNoVf9HX/p1/j/xeeDTPsNW', '周予', '13900139003', 'zhouyu@zhiyue.edu.cn', 'READER', 0, NULL, DATE_SUB(NOW(), INTERVAL 60 DAY), NOW());

-- 2. 图书分类
INSERT INTO book_category (id, name, code, description, sort_order, created_at, updated_at) VALUES
(1, '文学',     'LIT',  '中外文学名著、小说、散文与诗歌', 1, NOW(), NOW()),
(2, '计算机',   'CS',   '编程语言、软件开发、数据库与算法', 2, NOW(), NOW()),
(3, '历史',     'HIS',  '中国史、世界史与历史人物传记', 3, NOW(), NOW()),
(4, '经济管理', 'ECON', '经济学原理、管理学与投资理财', 4, NOW(), NOW()),
(5, '科学科普', 'SCI',  '物理、天文、生命科学等科普读物', 5, NOW(), NOW()),
(6, '艺术设计', 'ART',  '设计理论、艺术史与视觉鉴赏', 6, NOW(), NOW());

-- 3. 图书（available_stock 先初始化为 total_stock，脚本末尾根据借阅记录重新计算）
INSERT INTO book (id, isbn, title, author, publisher, publish_date, category_id, price, total_stock, available_stock, cover_url, description, status, borrow_count, created_at, updated_at) VALUES
(1,  '9787506365437', '活着',                       '余华',             '作家出版社',         '2012-08-01', 1, 39.50,  5, 5, NULL, '讲述了农村人福贵悲惨的人生遭遇，以及他在时代洪流中坚韧活着的故事。', 'ON_SHELF', 0, NOW(), NOW()),
(2,  '9787544253994', '百年孤独',                   '加西亚·马尔克斯',  '南海出版公司',       '2011-06-01', 1, 55.00,  4, 4, NULL, '魔幻现实主义文学代表作，描写布恩迪亚家族七代人的传奇故事。', 'ON_SHELF', 0, NOW(), NOW()),
(3,  '9787544258609', '白夜行',                     '东野圭吾',         '南海出版公司',       '2013-01-01', 1, 39.60,  3, 3, NULL, '日本推理小说家东野圭吾的代表作，讲述一段跨越十九年的罪与罚。', 'ON_SHELF', 0, NOW(), NOW()),
(4,  '9787020090006', '围城',                       '钱锺书',           '人民文学出版社',     '1991-02-01', 1, 36.00,  4, 4, NULL, '中国现代文学史上一部风格独特的讽刺小说，被誉为“新儒林外史”。', 'ON_SHELF', 0, NOW(), NOW()),
(5,  '9787111617280', '深入理解Java虚拟机（第3版）', '周志明',           '机械工业出版社',     '2019-12-01', 2, 129.00, 4, 4, NULL, '从内存管理、执行子系统、程序编译与优化、高效并发等角度全面剖析 JVM。', 'ON_SHELF', 0, NOW(), NOW()),
(6,  '9787115582522', 'Spring实战（第6版）',         'Craig Walls',      '人民邮电出版社',     '2022-05-01', 2, 119.80, 3, 3, NULL, '全面讲解 Spring 框架核心特性，涵盖 Spring Boot、Spring MVC 与响应式编程。', 'ON_SHELF', 0, NOW(), NOW()),
(7,  '9787115191120', 'MySQL必知必会',               'Ben Forta',        '人民邮电出版社',     '2009-01-01', 2, 49.00,  5, 5, NULL, '从最基础的 SELECT 查询讲起，系统介绍 MySQL 的检索、过滤、分组与事务等知识。', 'ON_SHELF', 0, NOW(), NOW()),
(8,  '9787111407010', '算法导论（原书第3版）',       'Thomas H. Cormen', '机械工业出版社',     '2013-01-01', 2, 128.00, 3, 3, NULL, '计算机算法领域的经典教材，全面覆盖排序、图论、动态规划等核心算法。', 'ON_SHELF', 0, NOW(), NOW()),
(9,  '9787213050114', '明朝那些事儿（第1部）',       '当年明月',         '浙江人民出版社',     '2011-09-01', 3, 45.00,  4, 4, NULL, '以幽默通俗的笔调讲述明朝三百年的历史，从朱元璋出生一直写到崇祯自缢。', 'ON_SHELF', 0, NOW(), NOW()),
(10, '9787508647357', '人类简史',                   '尤瓦尔·赫拉利',    '中信出版社',         '2014-11-01', 3, 68.00,  4, 4, NULL, '从认知革命、农业革命到科学革命，重新审视人类如何走到今天。', 'ON_SHELF', 0, NOW(), NOW()),
(11, '9787101052039', '万历十五年',                 '黄仁宇',           '中华书局',           '2007-01-01', 3, 42.00,  3, 3, NULL, '以 1587 年为切面，剖析明代社会与政治运作的深层结构。', 'ON_SHELF', 0, NOW(), NOW()),
(12, '9787301295663', '经济学原理（微观分册·第8版）', 'N.格里高利·曼昆', '北京大学出版社',     '2019-01-01', 4, 85.00,  3, 3, NULL, '经典经济学入门教材，以通俗语言阐述微观经济学的基本原理。', 'ON_SHELF', 0, NOW(), NOW()),
(13, '9787508663445', '穷查理宝典',                 '彼得·考夫曼',      '中信出版社',         '2016-08-01', 4, 88.00,  2, 2, NULL, '查理·芒格的演讲与思考集，介绍多元思维模型与投资智慧。', 'ON_SHELF', 0, NOW(), NOW()),
(14, '9787535732309', '时间简史',                   '史蒂芬·霍金',      '湖南科学技术出版社', '2010-04-01', 5, 45.00,  4, 4, NULL, '从大爆炸到黑洞，霍金带领读者探索宇宙的起源与命运。', 'ON_SHELF', 0, NOW(), NOW()),
(15, '9787536692930', '三体',                       '刘慈欣',           '重庆出版社',         '2008-01-01', 1, 58.00,  5, 5, NULL, '中国科幻小说里程碑之作，讲述人类文明与三体文明之间的博弈。', 'ON_SHELF', 0, NOW(), NOW()),
(16, '9787544841450', '万物简史',                   '比尔·布莱森',      '接力出版社',         '2016-01-01', 5, 59.80,  3, 3, NULL, '以幽默风趣的方式讲述从宇宙大爆炸到人类文明的科学发现史。', 'ON_SHELF', 0, NOW(), NOW()),
(17, '9787115430779', '写给大家看的设计书（第4版）', 'Robin Williams',   '人民邮电出版社',     '2016-08-01', 6, 59.00,  3, 3, NULL, '介绍亲密性、对齐、重复、对比四大设计原则，适合设计入门读者。', 'ON_SHELF', 0, NOW(), NOW()),
(18, '9787549402892', '艺术的故事',                 '贡布里希',         '广西美术出版社',     '2014-11-01', 6, 280.00, 2, 2, NULL, '西方艺术史经典入门读物，讲述从原始艺术到现代艺术的演进历程。', 'ON_SHELF', 0, NOW(), NOW()),
(19, '9787115216878', '代码整洁之道',               'Robert C. Martin', '人民邮电出版社',     '2010-01-01', 2, 59.00,  4, 4, NULL, '阐述编写整洁代码的原则、模式与实践，是软件工程领域的必读书目。', 'ON_SHELF', 0, NOW(), NOW()),
(20, '9787530216781', '平凡的世界（全三册）',       '路遥',             '北京十月文艺出版社', '2017-06-01', 1, 108.00, 4, 4, NULL, '以孙少安、孙少平两兄弟为中心，展现改革年代普通人的奋斗与爱情。', 'ON_SHELF', 0, NOW(), NOW()),
(21, '9787111544937', '深入理解计算机系统（原书第3版）', 'Randal E. Bryant', '机械工业出版社', '2016-11-01', 2, 139.00, 3, 3, NULL, '从程序员视角讲解计算机系统的底层原理，覆盖数据表示、汇编、存储器层次与并发。', 'OFF_SHELF', 0, NOW(), NOW());

-- 4. 借阅记录（日期基于当前日期动态生成，保证演示时数据始终“新鲜”）
INSERT INTO borrow_record (id, user_id, book_id, borrow_date, due_date, return_date, status, renew_count, fine, remark, created_at, updated_at) VALUES
(1,  2, 1,  DATE_SUB(CURDATE(), INTERVAL 60 DAY),  DATE_SUB(CURDATE(), INTERVAL 30 DAY), DATE_SUB(CURDATE(), INTERVAL 45 DAY), 'RETURNED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 60 DAY), DATE_SUB(NOW(), INTERVAL 45 DAY)),
(2,  2, 5,  DATE_SUB(CURDATE(), INTERVAL 12 DAY),  DATE_ADD(CURDATE(), INTERVAL 18 DAY), NULL,                                 'BORROWED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 12 DAY), DATE_SUB(NOW(), INTERVAL 12 DAY)),
(3,  2, 2,  DATE_SUB(CURDATE(), INTERVAL 36 DAY),  DATE_SUB(CURDATE(), INTERVAL 6 DAY),  NULL,                                 'OVERDUE',  0, 0.00, '已到期，等待读者归还', DATE_SUB(NOW(), INTERVAL 36 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY)),
(4,  2, 14, DATE_SUB(CURDATE(), INTERVAL 80 DAY),  DATE_SUB(CURDATE(), INTERVAL 50 DAY), DATE_SUB(CURDATE(), INTERVAL 55 DAY), 'RETURNED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 80 DAY), DATE_SUB(NOW(), INTERVAL 55 DAY)),
(5,  3, 15, DATE_SUB(CURDATE(), INTERVAL 8 DAY),   DATE_ADD(CURDATE(), INTERVAL 22 DAY), NULL,                                 'BORROWED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_SUB(NOW(), INTERVAL 8 DAY)),
(6,  3, 7,  DATE_SUB(CURDATE(), INTERVAL 45 DAY),  DATE_SUB(CURDATE(), INTERVAL 15 DAY), DATE_SUB(CURDATE(), INTERVAL 17 DAY), 'RETURNED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 45 DAY), DATE_SUB(NOW(), INTERVAL 17 DAY)),
(7,  3, 9,  DATE_SUB(CURDATE(), INTERVAL 40 DAY),  DATE_SUB(CURDATE(), INTERVAL 10 DAY), NULL,                                 'OVERDUE',  0, 0.00, '已到期，等待读者归还', DATE_SUB(NOW(), INTERVAL 40 DAY), DATE_SUB(NOW(), INTERVAL 10 DAY)),
(8,  3, 1,  DATE_SUB(CURDATE(), INTERVAL 75 DAY),  DATE_SUB(CURDATE(), INTERVAL 45 DAY), DATE_SUB(CURDATE(), INTERVAL 41 DAY), 'RETURNED', 0, 2.00, '逾期 4 天，罚金 2.00 元', DATE_SUB(NOW(), INTERVAL 75 DAY), DATE_SUB(NOW(), INTERVAL 41 DAY)),
(9,  3, 12, DATE_SUB(CURDATE(), INTERVAL 20 DAY),  DATE_ADD(CURDATE(), INTERVAL 25 DAY), NULL,                                 'BORROWED', 1, 0.00, '已续借 1 次', DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(10, 2, 19, DATE_SUB(CURDATE(), INTERVAL 5 DAY),   DATE_ADD(CURDATE(), INTERVAL 25 DAY), NULL,                                 'BORROWED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(11, 3, 4,  DATE_SUB(CURDATE(), INTERVAL 35 DAY),  DATE_SUB(CURDATE(), INTERVAL 5 DAY),  NULL,                                 'OVERDUE',  0, 0.00, '已到期，等待读者归还', DATE_SUB(NOW(), INTERVAL 35 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(12, 2, 10, DATE_SUB(CURDATE(), INTERVAL 50 DAY),  DATE_SUB(CURDATE(), INTERVAL 20 DAY), DATE_SUB(CURDATE(), INTERVAL 18 DAY), 'RETURNED', 0, 1.00, '逾期 2 天，罚金 1.00 元', DATE_SUB(NOW(), INTERVAL 50 DAY), DATE_SUB(NOW(), INTERVAL 18 DAY)),
(13, 2, 3,  DATE_SUB(CURDATE(), INTERVAL 120 DAY), DATE_SUB(CURDATE(), INTERVAL 90 DAY), DATE_SUB(CURDATE(), INTERVAL 100 DAY),'RETURNED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 120 DAY), DATE_SUB(NOW(), INTERVAL 100 DAY)),
(14, 3, 6,  DATE_SUB(CURDATE(), INTERVAL 150 DAY), DATE_SUB(CURDATE(), INTERVAL 120 DAY),DATE_SUB(CURDATE(), INTERVAL 125 DAY),'RETURNED', 0, 0.00, NULL, DATE_SUB(NOW(), INTERVAL 150 DAY), DATE_SUB(NOW(), INTERVAL 125 DAY));

-- 5. 根据借阅记录回写图书的可借库存与累计借阅次数，保证数据一致性
UPDATE book b
SET b.available_stock = b.total_stock - (
        SELECT COUNT(*) FROM borrow_record r
        WHERE r.book_id = b.id AND r.status IN ('BORROWED', 'OVERDUE')
    ),
    b.borrow_count = (
        SELECT COUNT(*) FROM borrow_record r WHERE r.book_id = b.id
    );

-- 6. 一条系统初始化日志
INSERT INTO sys_log (user_id, username, module, action, method, request_uri, http_method, params, ip, duration_ms, success, error_msg, created_at)
VALUES (NULL, 'system', '系统管理', '初始化演示数据', 'sql.init', '/sql/init.sql', 'SCRIPT', NULL, '127.0.0.1', 0, 1, NULL, NOW());
