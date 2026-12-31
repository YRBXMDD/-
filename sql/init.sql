-- ============================================================
-- 知阅图书借阅管理系统 - 数据库表结构
-- 数据库：library24103245（MySQL 8.0，字符集 utf8mb4）
-- 说明：共 8 张表，borrow_record 作为核心关联表连接 sys_user 与 book，
--       形成“用户 - 借阅记录 - 图书 - 分类”的完整关系链。
-- ============================================================

CREATE DATABASE IF NOT EXISTS library24103245
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;

USE library24103245;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS sys_notify;
DROP TABLE IF EXISTS book_reserve;
DROP TABLE IF EXISTS fine_payment;
DROP TABLE IF EXISTS sys_log;
DROP TABLE IF EXISTS borrow_record;
DROP TABLE IF EXISTS book;
DROP TABLE IF EXISTS book_category;
DROP TABLE IF EXISTS sys_user;
SET FOREIGN_KEY_CHECKS = 1;

-- 1. 系统用户表
CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username    VARCHAR(50)  NOT NULL COMMENT '登录账号（唯一）',
    password    VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 加密）',
    real_name   VARCHAR(50)  NOT NULL COMMENT '真实姓名',
    phone       VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
    email       VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    role        VARCHAR(20)  NOT NULL DEFAULT 'READER' COMMENT '角色：ADMIN-管理员，READER-读者',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    avatar      VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username),
    KEY idx_user_role (role),
    CONSTRAINT chk_user_role CHECK (role IN ('ADMIN', 'READER')),
    CONSTRAINT chk_user_status CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统用户表';

-- 2. 图书分类表
CREATE TABLE book_category (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '分类ID',
    name        VARCHAR(50)  NOT NULL COMMENT '分类名称（唯一）',
    code        VARCHAR(20)  NOT NULL COMMENT '分类编码（唯一）',
    description VARCHAR(200) DEFAULT NULL COMMENT '分类描述',
    sort_order  INT          NOT NULL DEFAULT 0 COMMENT '排序值（越小越靠前）',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_name (name),
    UNIQUE KEY uk_category_code (code),
    CONSTRAINT chk_category_sort CHECK (sort_order >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '图书分类表';

-- 3. 图书表（category_id 外键关联 book_category）
CREATE TABLE book (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '图书ID',
    isbn            VARCHAR(20)   NOT NULL COMMENT 'ISBN 编号（唯一）',
    title           VARCHAR(150)  NOT NULL COMMENT '书名',
    author          VARCHAR(100)  NOT NULL COMMENT '作者',
    publisher       VARCHAR(100)  DEFAULT NULL COMMENT '出版社',
    publish_date    DATE          DEFAULT NULL COMMENT '出版日期',
    category_id     BIGINT        NOT NULL COMMENT '所属分类ID',
    price           DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '定价（元）',
    total_stock     INT           NOT NULL DEFAULT 0 COMMENT '馆藏总数',
    available_stock INT           NOT NULL DEFAULT 0 COMMENT '当前可借数量',
    cover_url       VARCHAR(255)  DEFAULT NULL COMMENT '封面图片地址',
    description     TEXT          DEFAULT NULL COMMENT '图书简介',
    status          VARCHAR(20)   NOT NULL DEFAULT 'ON_SHELF' COMMENT '状态：ON_SHELF-在架，OFF_SHELF-下架',
    borrow_count    INT           NOT NULL DEFAULT 0 COMMENT '累计借阅次数',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_book_isbn (isbn),
    KEY idx_book_category (category_id),
    KEY idx_book_title (title),
    CONSTRAINT fk_book_category FOREIGN KEY (category_id) REFERENCES book_category (id),
    CONSTRAINT chk_book_status CHECK (status IN ('ON_SHELF', 'OFF_SHELF')),
    CONSTRAINT chk_book_price CHECK (price >= 0),
    CONSTRAINT chk_book_stock CHECK (total_stock >= 0 AND available_stock >= 0 AND available_stock <= total_stock),
    CONSTRAINT chk_book_borrow_cnt CHECK (borrow_count >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '图书表';

-- 4. 借阅记录表（user_id 关联 sys_user，book_id 关联 book）
CREATE TABLE borrow_record (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '借阅记录ID',
    user_id     BIGINT        NOT NULL COMMENT '借阅人ID',
    book_id     BIGINT        NOT NULL COMMENT '图书ID',
    borrow_date DATE          NOT NULL COMMENT '借出日期',
    due_date    DATE          NOT NULL COMMENT '应还日期',
    return_date DATE          DEFAULT NULL COMMENT '实际归还日期',
    status      VARCHAR(20)   NOT NULL DEFAULT 'BORROWED' COMMENT '状态：BORROWED-借阅中，RETURNED-已归还，OVERDUE-已逾期',
    active_flag TINYINT       GENERATED ALWAYS AS (
        CASE WHEN status IN ('BORROWED', 'OVERDUE') THEN 1 ELSE NULL END
    ) STORED COMMENT '在借标志：1=在借，NULL=已归还（生成列，用于唯一约束）',
    renew_count INT           NOT NULL DEFAULT 0 COMMENT '已续借次数',
    fine        DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '逾期罚金（元）',
    remark      VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_borrow_user (user_id),
    KEY idx_borrow_book (book_id),
    KEY idx_borrow_status (status),
    KEY idx_borrow_borrow_date (borrow_date),
    KEY idx_borrow_return_date (return_date),
    KEY idx_borrow_status_due (status, due_date),
    UNIQUE KEY uk_borrow_active (user_id, book_id, active_flag),
    CONSTRAINT fk_borrow_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_borrow_book FOREIGN KEY (book_id) REFERENCES book (id),
    CONSTRAINT chk_borrow_status CHECK (status IN ('BORROWED', 'RETURNED', 'OVERDUE')),
    CONSTRAINT chk_borrow_renew CHECK (renew_count >= 0),
    CONSTRAINT chk_borrow_fine CHECK (fine >= 0),
    CONSTRAINT chk_borrow_dates CHECK (due_date >= borrow_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '借阅记录表';

-- 5. 系统操作日志表（AOP 切面自动写入）
CREATE TABLE sys_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    user_id      BIGINT       DEFAULT NULL COMMENT '操作人ID',
    username     VARCHAR(50)  DEFAULT NULL COMMENT '操作人账号',
    module       VARCHAR(50)  DEFAULT NULL COMMENT '业务模块',
    action       VARCHAR(50)  DEFAULT NULL COMMENT '操作动作',
    method       VARCHAR(200) DEFAULT NULL COMMENT 'Controller 方法',
    request_uri  VARCHAR(255) DEFAULT NULL COMMENT '请求地址',
    http_method  VARCHAR(10)  DEFAULT NULL COMMENT '请求方式',
    params       VARCHAR(1500) DEFAULT NULL COMMENT '请求参数（密码已脱敏）',
    ip           VARCHAR(64)  DEFAULT NULL COMMENT '客户端 IP',
    duration_ms  BIGINT       NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    success      TINYINT      NOT NULL DEFAULT 1 COMMENT '是否成功：1-成功，0-失败',
    error_msg    VARCHAR(500) DEFAULT NULL COMMENT '异常信息',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_log_created_at (created_at),
    KEY idx_log_username (username),
    KEY idx_log_module (module)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统操作日志表';

-- 6. 逾期罚金缴费单表（借阅记录 1:N 缴费单；一次罚金对应一条有效缴费单）
CREATE TABLE fine_payment (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '缴费单ID',
    borrow_record_id BIGINT        NOT NULL COMMENT '借阅记录ID',
    user_id          BIGINT        NOT NULL COMMENT '缴费用户ID',
    out_trade_no     VARCHAR(64)   NOT NULL COMMENT '商户订单号（唯一）',
    amount           DECIMAL(10,2) NOT NULL COMMENT '缴费金额（元）',
    channel          VARCHAR(20)   NOT NULL DEFAULT 'MOCK' COMMENT '支付渠道：ALIPAY_SANDBOX / MOCK',
    status           VARCHAR(20)   NOT NULL DEFAULT 'UNPAID' COMMENT '状态：UNPAID-待支付，PAID-已支付，CLOSED-已关闭',
    trade_no         VARCHAR(64)   DEFAULT NULL COMMENT '第三方交易号',
    paid_at          DATETIME      DEFAULT NULL COMMENT '支付完成时间',
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_fine_out_trade_no (out_trade_no),
    KEY idx_fine_record (borrow_record_id),
    KEY idx_fine_user (user_id),
    KEY idx_fine_status (status),
    CONSTRAINT fk_fine_record FOREIGN KEY (borrow_record_id) REFERENCES borrow_record (id),
    CONSTRAINT fk_fine_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT chk_fine_status CHECK (status IN ('UNPAID', 'PAID', 'CLOSED')),
    CONSTRAINT chk_fine_amount CHECK (amount >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '逾期罚金缴费单表';

-- 7. 图书预约表（无库存时预约，到书后提醒优先借阅）
CREATE TABLE book_reserve (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '预约ID',
    user_id      BIGINT       NOT NULL COMMENT '预约人ID',
    book_id      BIGINT       NOT NULL COMMENT '图书ID',
    status       VARCHAR(20)  NOT NULL DEFAULT 'WAITING' COMMENT 'WAITING/FULFILLED/CANCELLED/EXPIRED',
    active_flag  TINYINT      GENERATED ALWAYS AS (
        CASE WHEN status = 'WAITING' THEN 1 ELSE NULL END
    ) STORED COMMENT '有效预约标志（生成列，用于唯一约束）',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    expires_at   DATETIME     NOT NULL COMMENT '预约过期时间',
    fulfilled_at DATETIME     DEFAULT NULL COMMENT '履约时间',
    PRIMARY KEY (id),
    KEY idx_reserve_user (user_id),
    KEY idx_reserve_book_status (book_id, status),
    UNIQUE KEY uk_reserve_active (user_id, book_id, active_flag),
    CONSTRAINT fk_reserve_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_reserve_book FOREIGN KEY (book_id) REFERENCES book (id),
    CONSTRAINT chk_reserve_status CHECK (status IN ('WAITING', 'FULFILLED', 'CANCELLED', 'EXPIRED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '图书预约表';

-- 8. 读者消息通知表（到期/逾期/预约到书提醒）
CREATE TABLE sys_notify (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '消息ID',
    user_id          BIGINT        NOT NULL COMMENT '接收人ID',
    borrow_record_id BIGINT        DEFAULT NULL COMMENT '关联借阅记录ID',
    reserve_id       BIGINT        DEFAULT NULL COMMENT '关联预约ID',
    type             VARCHAR(30)   NOT NULL COMMENT 'DUE_SOON/OVERDUE/RESERVE_READY',
    title            VARCHAR(100)  NOT NULL COMMENT '消息标题',
    content          VARCHAR(300)  NOT NULL COMMENT '消息内容',
    is_read          TINYINT       NOT NULL DEFAULT 0 COMMENT '0-未读，1-已读',
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_notify_user_read (user_id, is_read),
    CONSTRAINT fk_notify_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT chk_notify_read CHECK (is_read IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '读者消息通知表';

-- ============================================================
-- 知阅图书借阅管理系统 - 初始化测试数据
-- 警告：以下为本地演示弱口令，禁止用于公网/生产环境；生产须重置密码并开启首次登录强制改密
-- 演示账号：
--   管理员  admin  / admin123
--   读者    reader / 123456   （林小阅）
--   读者    chenxi / 123456   （陈曦）
--   读者    zhouyu / 123456   （周予，已禁用，用于演示禁用账号无法登录）
-- 数据规模：4 个用户、6 个分类、36 本图书（每个分类 6 本，含 1 本已下架 id=21）、
--           14 条借阅记录、1 条初始化日志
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

-- 3. 图书（每个分类 6 本；available_stock 先初始化为 total_stock，脚本末尾根据借阅记录重新计算）
INSERT INTO book (id, isbn, title, author, publisher, publish_date, category_id, price, total_stock, available_stock, cover_url, description, status, borrow_count, created_at, updated_at) VALUES
-- 文学（id 1~4、15、20）
(1,  '9787506365437', '活着',                       '余华',             '作家出版社',         '2012-08-01', 1, 39.50,  5, 5, NULL, '地主少爷福贵嗜赌成性，终至家道中落。小说以他坎坷的一生为线索，写尽普通人在时代洪流中承受苦难、坚韧活着的生命力量。', 'ON_SHELF', 0, NOW(), NOW()),
(2,  '9787544253994', '百年孤独',                   '加西亚·马尔克斯',  '南海出版公司',       '2011-06-01', 1, 55.00,  4, 4, NULL, '魔幻现实主义文学代表作，描写布恩迪亚家族七代人在马孔多小镇的兴衰与轮回，被誉为“再现拉丁美洲历史社会图景的鸿篇巨著”。', 'ON_SHELF', 0, NOW(), NOW()),
(3,  '9787544258609', '白夜行',                     '东野圭吾',         '南海出版公司',       '2013-01-01', 1, 39.60,  3, 3, NULL, '东野圭吾推理小说代表作。一桩尘封十九年的当铺命案，牵引出两个少年少女彼此依存又相互毁灭的人生，被誉为“最绝望的念想，最悲恸的守望”。', 'ON_SHELF', 0, NOW(), NOW()),
(4,  '9787020090006', '围城',                       '钱锺书',           '人民文学出版社',     '1991-02-01', 1, 36.00,  4, 4, NULL, '钱锺书唯一的长篇小说。以方鸿渐留学归国后的经历为主线，用机智犀利的语言刻画抗战时期知识分子的群像，被誉为“新儒林外史”。', 'ON_SHELF', 0, NOW(), NOW()),
(15, '9787536692930', '三体',                       '刘慈欣',           '重庆出版社',         '2008-01-01', 1, 58.00,  5, 5, NULL, '中国科幻文学里程碑之作，讲述人类文明与三体文明之间的初次接触与生死博弈，融合硬核物理想象与宏大的宇宙社会学设定。', 'ON_SHELF', 0, NOW(), NOW()),
(20, '9787530216781', '平凡的世界（全三册）',       '路遥',             '北京十月文艺出版社', '2017-06-01', 1, 108.00, 4, 4, NULL, '以孙少安、孙少平两兄弟为中心，展现 1975 至 1985 年间中国城乡社会的巨大变迁与普通人的奋斗、爱情和尊严。', 'ON_SHELF', 0, NOW(), NOW()),
-- 计算机（id 5~8、19、21；id=21 已下架）
(5,  '9787111617280', '深入理解Java虚拟机（第3版）', '周志明',           '机械工业出版社',     '2019-12-01', 2, 129.00, 4, 4, NULL, '从内存管理与垃圾回收、执行子系统、程序编译与优化、高效并发四个维度全面剖析 JVM，是 Java 开发者进阶与面试准备的经典读物。', 'ON_SHELF', 0, NOW(), NOW()),
(6,  '9787115582522', 'Spring实战（第6版）',         'Craig Walls',      '人民邮电出版社',     '2022-05-01', 2, 119.80, 3, 3, NULL, '全面讲解 Spring 框架核心特性，涵盖 IoC 容器、AOP、事务、Spring MVC、Spring Boot 与响应式编程，示例贴近工程实践。', 'ON_SHELF', 0, NOW(), NOW()),
(7,  '9787115191120', 'MySQL必知必会',               'Ben Forta',        '人民邮电出版社',     '2009-01-01', 2, 49.00,  5, 5, NULL, '从最基础的 SELECT 查询讲起，由浅入深介绍数据检索、过滤、分组、联结、子查询、事务与约束，适合 MySQL 初学者快速上手。', 'ON_SHELF', 0, NOW(), NOW()),
(8,  '9787111407010', '算法导论（原书第3版）',       'Thomas H. Cormen', '机械工业出版社',     '2013-01-01', 2, 128.00, 3, 3, NULL, '计算机算法领域的权威教材，系统覆盖排序、数据结构、图论、动态规划、贪心算法与 NP 完全性等核心内容，兼顾理论严谨与工程实用。', 'ON_SHELF', 0, NOW(), NOW()),
(19, '9787115216878', '代码整洁之道',               'Robert C. Martin', '人民邮电出版社',     '2010-01-01', 2, 59.00,  4, 4, NULL, '阐述命名、函数、注释、错误处理、单元测试与重构等编写整洁代码的原则、模式与实践，是软件工程领域的必读书目。', 'ON_SHELF', 0, NOW(), NOW()),
(21, '9787111544937', '深入理解计算机系统（原书第3版）', 'Randal E. Bryant', '机械工业出版社', '2016-11-01', 2, 139.00, 3, 3, NULL, '从程序员视角讲解计算机系统底层原理，覆盖数据表示、汇编、存储器层次、链接、异常控制流、虚拟内存与并发编程，是计算机专业经典教材。', 'OFF_SHELF', 0, NOW(), NOW()),
-- 历史（id 9~11、22~24）
(9,  '9787213050114', '明朝那些事儿（第1部）',       '当年明月',         '浙江人民出版社',     '2011-09-01', 3, 45.00,  4, 4, NULL, '以幽默通俗的笔调讲述明朝历史，从朱元璋出生写到靖难之役，让原本严肃的历史读来生动有趣，是普及明史的经典通俗读物。', 'ON_SHELF', 0, NOW(), NOW()),
(10, '9787508647357', '人类简史',                   '尤瓦尔·赫拉利',    '中信出版社',         '2014-11-01', 3, 68.00,  4, 4, NULL, '从认知革命、农业革命到科学革命，作者以宏大视角重新审视智人如何走到今天，是一部横跨历史学、人类学与生物学的思想力作。', 'ON_SHELF', 0, NOW(), NOW()),
(11, '9787101052039', '万历十五年',                 '黄仁宇',           '中华书局',           '2007-01-01', 3, 42.00,  3, 3, NULL, '以万历十五年（1587 年）为切面，选取皇帝、首辅、将领、思想家等人物，剖析明代政治、社会与文化的深层结构，开创“大历史观”写法。', 'ON_SHELF', 0, NOW(), NOW()),
(22, '9787213050121', '明朝那些事儿（第2部）',       '当年明月',         '浙江人民出版社',     '2011-09-01', 3, 45.00,  3, 3, NULL, '延续幽默通俗的叙事风格，讲述永乐盛世、郑和下西洋、土木之变到夺门之变等历史大事件，展现明朝前期的权力更迭与人物命运。', 'ON_SHELF', 0, NOW(), NOW()),
(23, '9787101003048', '史记（全十册）',               '司马迁',           '中华书局',           '2014-08-01', 3, 268.00, 2, 2, NULL, '司马迁所著纪传体通史，记载上起黄帝下至汉武帝三千余年历史，被鲁迅誉为“史家之绝唱，无韵之离骚”，中华书局点校本为通行版本。', 'ON_SHELF', 0, NOW(), NOW()),
(24, '9787301109489', '全球通史',                     '斯塔夫里阿诺斯',   '北京大学出版社',     '2006-10-01', 3, 108.00, 3, 3, NULL, '斯塔夫里阿诺斯以全球视野打破地域局限，梳理从史前人类到 21 世纪的世界文明演进脉络，是全球史课程的经典教材。', 'ON_SHELF', 0, NOW(), NOW()),
-- 经济管理（id 12~13、25~28）
(12, '9787301295663', '经济学原理（微观分册·第8版）', 'N.格里高利·曼昆', '北京大学出版社',     '2019-01-01', 4, 85.00,  3, 3, NULL, '经典经济学入门教材，以通俗语言与贴近生活的案例阐述供求、弹性、市场结构、福利与外部性等微观经济学基本原理。', 'ON_SHELF', 0, NOW(), NOW()),
(13, '9787508663445', '穷查理宝典',                   '彼得·考夫曼',      '中信出版社',         '2016-08-01', 4, 88.00,  2, 2, NULL, '查理·芒格的演讲、箴言与思考集，系统呈现其多元思维模型与价值投资哲学，被视为理解商业与人生的智慧读本。', 'ON_SHELF', 0, NOW(), NOW()),
(25, '9787508684031', '原则',                         '瑞·达利欧',        '中信出版社',         '2018-01-01', 4, 98.00,  4, 4, NULL, '桥水基金创始人瑞·达利欧总结其四十年商业与投资生涯中的决策原则，围绕极度求真、极度透明与创意择优展开，兼具方法论与实操价值。', 'ON_SHELF', 0, NOW(), NOW()),
(26, '9787550283260', '影响力',                       '罗伯特·西奥迪尼',  '北京联合出版公司',   '2016-09-01', 4, 58.00,  3, 3, NULL, '西奥迪尼从心理学角度剖析互惠、承诺与一致、社会认同、喜好、权威与稀缺六大说服原理，揭示日常决策背后的无形影响机制。', 'ON_SHELF', 0, NOW(), NOW()),
(27, '9787508649719', '从0到1：开启商业与未来的秘密', '彼得·蒂尔',        '中信出版社',         '2015-01-01', 4, 45.00,  3, 3, NULL, '彼得·蒂尔围绕创新、垄断、竞争与创业团队等话题，阐述如何创造全新的产品与商业模式，是硅谷创业者的必读之作。', 'ON_SHELF', 0, NOW(), NOW()),
(28, '9787508690490', '薛兆丰经济学讲义',             '薛兆丰',           '中信出版社',         '2018-07-01', 4, 68.00,  4, 4, NULL, '以生活中的真实案例讲解成本、需求、价格、产权与制度等经济学核心概念，帮助读者用经济学视角理解日常世界。', 'ON_SHELF', 0, NOW(), NOW()),
-- 科学科普（id 14、16、29~32）
(14, '9787535732309', '时间简史',                     '史蒂芬·霍金',      '湖南科学技术出版社', '2010-04-01', 5, 45.00,  4, 4, NULL, '从大爆炸到黑洞，霍金以通俗优美的语言带领读者探索宇宙的起源、时空的本性、夸克与黑洞理论，是影响深远的科普经典。', 'ON_SHELF', 0, NOW(), NOW()),
(16, '9787544841450', '万物简史',                     '比尔·布莱森',      '接力出版社',         '2016-01-01', 5, 59.80,  3, 3, NULL, '以幽默风趣的笔调讲述从宇宙大爆炸到人类文明的科学发现史，涵盖物理、地质、生物等众多领域，是一部可读性极强的科普读物。', 'ON_SHELF', 0, NOW(), NOW()),
(29, '9787508694498', '自私的基因',                   '理查德·道金斯',    '中信出版社',         '2018-11-01', 5, 78.00,  3, 3, NULL, '道金斯从基因视角重新解释生物进化，提出“自私的基因”与“模因”等概念，改变了人们理解生命、利他与文化的角度。', 'ON_SHELF', 0, NOW(), NOW()),
(30, '9787535794620', '宇宙的琴弦',                   '布赖恩·格林',      '湖南科学技术出版社', '2018-05-01', 5, 68.00,  3, 3, NULL, '物理学家布赖恩·格林以通俗语言介绍超弦理论，探讨宇宙的基本组成、额外维度以及统一相对论与量子力学的不懈努力。', 'ON_SHELF', 0, NOW(), NOW()),
(31, '9787550213477', '上帝掷骰子吗？',               '曹天元',           '北京联合出版公司',   '2013-01-01', 5, 45.00,  4, 4, NULL, '一部讲述量子物理发展史的科普作品，围绕波粒二象性、不确定性原理与薛定谔的猫等话题，还原物理学家们的探索与争论。', 'ON_SHELF', 0, NOW(), NOW()),
(32, '9787020079667', '昆虫记',                       '让-亨利·法布尔',   '人民文学出版社',     '2010-04-01', 5, 28.00,  4, 4, NULL, '法布尔以毕生观察写就的昆虫学巨著，生动记录蝉、螳螂、蜘蛛、蜜蜂等昆虫的习性、本能与生存智慧，兼具科学价值与文学韵味。', 'ON_SHELF', 0, NOW(), NOW()),
-- 艺术设计（id 17~18、33~36）
(17, '9787115430779', '写给大家看的设计书（第4版）', 'Robin Williams',   '人民邮电出版社',     '2016-08-01', 6, 59.00,  3, 3, NULL, '介绍亲密性、对齐、重复、对比四大设计原则，配合大量前后对比案例，帮助非设计专业的读者快速建立版式审美与实操能力。', 'ON_SHELF', 0, NOW(), NOW()),
(18, '9787549402892', '艺术的故事',                   '贡布里希',         '广西美术出版社',     '2014-11-01', 6, 280.00, 2, 2, NULL, '西方艺术史经典入门读物，从原始岩画、希腊雕塑、文艺复兴一直讲到现代艺术，语言平实亲切，是全球读者最多的艺术史著作之一。', 'ON_SHELF', 0, NOW(), NOW()),
(33, '9787209040954', '设计中的设计',                 '原研哉',           '山东人民出版社',     '2006-11-01', 6, 48.00,  3, 3, NULL, '日本设计大师原研哉对设计本质的思考，从无印良品、长野冬奥会等案例出发，阐释“再设计”理念与东方美学在设计中的应用。', 'ON_SHELF', 0, NOW(), NOW()),
(34, '9787108030377', '美的历程',                     '李泽厚',           '生活·读书·新知三联书店', '2009-07-01', 6, 39.00, 4, 4, NULL, '李泽厚以宏观视野梳理中国从远古图腾、青铜艺术、唐诗宋词到明清文艺的审美流变，是一部影响广泛的中国美学史著作。', 'ON_SHELF', 0, NOW(), NOW()),
(35, '9787508648330', '设计心理学1：日常的设计',     '唐纳德·诺曼',      '中信出版社',         '2015-05-01', 6, 59.00,  3, 3, NULL, '唐纳德·诺曼从认知心理学角度分析日常物品的设计缺陷，提出示能与映射、反馈与约束等概念，是交互设计与产品设计的经典入门书。', 'ON_SHELF', 0, NOW(), NOW()),
(36, '9787500688730', '配色设计原理',                 '奥博斯科编辑部',   '中国青年出版社',     '2009-01-01', 6, 59.00,  3, 3, NULL, '系统讲解色彩的基础知识、配色方法与视觉心理，结合大量商业案例拆解不同主题下的配色思路，适合平面与视觉设计入门读者。', 'ON_SHELF', 0, NOW(), NOW());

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
