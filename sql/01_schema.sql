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
