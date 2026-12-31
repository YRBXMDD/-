# 知阅 · 图书借阅管理系统

> 基于 **SSM（Spring + Spring MVC + MyBatis）** 的图书借阅 Web 应用，采用 MVC 分层与前后端分离设计，覆盖用户认证、馆藏管理、借阅全流程、文件上传、AOP 操作审计、Redis 缓存与数据可视化看板。

- **课程**：软件体系结构与架构技术实训（2026—2027 学年第一学期）
- **班级**：24 计算机应用工程（本）2 班
- **作者**：余融斌（24103245）
- **指导教师**：李小通

![数据看板](docs/screenshots/02-dashboard-admin.png)

---

## 一、功能概览

| 模块 | 主要功能 | 角色 |
|---|---|---|
| 认证与个人中心 | 注册、登录（BCrypt 密码加密）、退出、会话校验、修改资料、修改密码 | 全部 |
| 图书管理 | 多条件查询（关键词 / 分类 / 状态 / 仅看可借 / 排序）+ 分页、详情、新增、编辑、下架、删除、封面上传 | 读者查询 / 管理员维护 |
| 图书分类 | 分类列表与图书数量统计、卡片式浏览、新增、编辑、删除（含图书时禁止删除） | 读者浏览 / 管理员维护 |
| 借阅管理 | 借书、续借、归还、我的借阅、全部借阅记录（管理员）、逾期自动标记、逾期罚金计算 | 读者 / 管理员 |
| 罚金缴纳 | 逾期罚金在线缴纳（支付宝沙箱 RSA2 加签；未配置时本地模拟收银台）、我的缴费记录、幂等与主动查单确认 | 读者 |
| AI 图书助手 | 接入 DeepSeek 大模型：馆藏问答、智能荐书；无 Key / 超时自动降级为本地检索 | 全部 |
| 运行监控 | 复用 AOP 日志统计近 24h 调用量、成功率、耗时、模块分布、慢操作 TOP6 与已收罚金 | 管理员 |
| 数据大屏 | 全屏可视化：8 项核心指标 + 分类环图 + 借还趋势 + 热门榜 + 最近借阅，30s 自动刷新 | 全部 |
| 用户管理 | 用户分页与筛选、新增、编辑、启用 / 禁用、重置密码、删除（有借阅记录时禁止） | 管理员 |
| 消息中心 | 借阅即将到期（3 天内）、逾期与预约到书提醒；未读角标、单条/全部已读 | 全部 |
| 图书预约 | 无库存时预约（7 天有效），到书提醒并优先借阅，禁止非预约人抢借，过期自动释放 | 全部 / 管理员查看全部 |
| 报表导出 | 图书清单、借阅记录、罚金缴费单 CSV 导出（UTF-8 BOM，防公式注入） | 管理员 |
| 系统监控 | Spring AOP 全流程操作日志：操作人、模块、动作、参数（密码/验证码脱敏）、IP、耗时、结果、异常；日志查询与详情、GET 采样率配置 | 管理员 |
| 数据看板 | 馆藏 / 用户 / 借阅 / 逾期指标、分类分布环形图、近 6 个月借还趋势柱状图、热门图书 TOP5、最近借阅动态 | 全部 |
| 技术亮点 | Redis 缓存（SCAN + 熔断 + 事务后失效）、RBAC 权限实时生效、支付宝沙箱支付、AI 大模型助手、AOP 审计、并发一致性、CSRF/CSP 安全链、手写 SVG 数据大屏 | — |

### 评分点对照

| 考核要求 | 实现说明 |
|---|---|
| SSM + MVC 分层 + 前后端分离（5 分） | Spring 6.2.19 / Spring MVC / MyBatis 3.5.19；Controller → Service → Mapper 三层；前端为独立静态 SPA，通过 REST JSON 接口交互，无服务端渲染 |
| 注册 / 登录（密码加密）/ 退出（5 分） | `POST /api/auth/register`、`/login`、`/logout`、`/captcha`（算术图形验证码）；BCrypt 加盐哈希存储；会话 Cookie + 拦截器校验 + 密码变更即时失效旧会话 |
| 完整 CRUD（5 分） | 图书、分类、用户均支持新增 / 查询 / 修改 / 删除，含业务约束校验 |
| 多条件查询 + 分页（5 分） | MyBatis 动态 SQL `<where>/<if>/<choose>` + `LIMIT` 分页；图书 / 借阅 / 用户 / 日志均支持组合筛选 |
| 文件 / 图片上传（5 分） | 管理员上传图书封面，限制 5MB、扩展名白名单、Content-Type 与文件头魔数校验，按年月分目录存储，返回可访问 URL |
| AOP 系统监控（5 分） | `@LogOperation` + `OperationLogAspect` 环绕通知记录全部 Controller 调用，密码字段脱敏，写入 `sys_log` 表并提供查询页面 |
| 完整业务流程（20 分） | 借书 → 续借 → 归还 / 逾期：库存原子扣减、借阅上限（5 册）、重复借阅校验、30 天借期、1 次续借 +15 天、逾期 ¥0.50/天，事务保证一致性 |
| 数据库设计（5 分） | 8 张表：`sys_user`、`book_category`、`book`、`borrow_record`、`sys_log`、`fine_payment`、`book_reserve`、`sys_notify`；`book→book_category`、`borrow_record→sys_user/book`、`fine_payment→borrow_record/sys_user` 外键关联 |
| 文档规范（15 分） | `docs/01` 系统介绍与功能清单、`docs/02` 数据库设计文档（含 ER 图）、`docs/03` API 接口文档 |
| 演示视频（10 分） | `docs/05-演示视频脚本.md` 提供 5~6 分钟逐段讲解脚本与录制要点 |
| 技术亮点（10 分） | ① Redis 缓存（SCAN + 熔断 + 事务提交后失效）；② RBAC + 权限实时生效；③ 逾期罚金支付宝沙箱支付（含本地模拟收银台降级）；④ AI 图书助手（DeepSeek + 本地检索降级）；⑤ 运行监控与全屏数据大屏；⑥ AOP 日志审计 + 安全响应头 CSP/CSRF；另含并发行锁、上传魔数校验等 |

---

## 二、技术栈

| 类别 | 选型 | 版本 |
|---|---|---|
| JDK | Amazon Corretto / OpenJDK（编译目标 17） | 17+（实测 23.0.2） |
| 构建 | Maven（war 打包） | 3.9.8+（实测 3.9.16） |
| IoC / AOP / 事务 | Spring Framework | 6.2.19 |
| Web 层 | Spring MVC（Jakarta Servlet） | 6.2.19 |
| 持久层 | MyBatis + mybatis-spring | 3.5.19 / 3.0.5 |
| 数据库 | MySQL | 8.0.41 |
| 连接池 | HikariCP | 5.1.0 |
| 缓存 | Redis + Lettuce | 6.3.2.RELEASE |
| 密码加密 | spring-security-crypto（BCrypt） | 6.3.4 |
| JSON | Jackson | 2.18.4 |
| 日志 | SLF4J + Logback | 2.0.17 / 1.5.18 |
| 容器 | Apache Tomcat（Jakarta EE 10） | 10.1.63 |
| 前端 | 原生 HTML5 + CSS3 + ES6（单页应用，无外部 CDN 依赖） | — |

> 注意：项目使用 Jakarta Servlet 6.0 API，需部署到 **Tomcat 10.1+**，不能使用 Tomcat 8/9（javax.servlet）。

---

## 三、项目结构

```text
library-ssm/
├── pom.xml                              Maven 配置（war 打包、-parameters 编译参数）
├── README.md
├── sql/
│   ├── 01_schema.sql                    建库建表脚本（8 张表，含 CHECK 与唯一约束）
│   ├── 02_data.sql                      初始化测试数据
│   └── init.sql                         一键导入（schema + data）
├── docs/                                提交文档与界面截图
│   ├── 01-系统介绍与功能清单.md
│   ├── 02-数据库设计文档.md
│   ├── 03-API接口文档.md
│   ├── 04-部署运行说明.md
│   ├── 05-演示视频脚本.md
│   ├── 06-测试报告.md
│   ├── 07-需求文档.md                    软件需求规格说明书（FR / NFR / 业务规则 / 追踪矩阵）
│   ├── 08-P1优化记录.md                  第一批 P1 工程优化记录（并发 / 权限实时 / 限流 / 日志 / Redis / 配置）
│   ├── 09-P2优化记录.md                  第二批 P2 优化记录（安全响应头 / 封面清理 / 删除行锁 / 分页上限）
│   ├── 10-亮点扩展说明.md                罚金缴纳 / AI 助手 / 运行监控 / 数据大屏 / 性能基准
│   ├── docx/                            可直接提交的 Word 版本文档（01~10 共 10 份）
│   └── screenshots/                     系统实际运行截图（Edge 自动化截取）
├── scripts/
│   ├── e2e_test.py                      接口全流程自动化测试（126 项断言，详见 e2e.log）
│   ├── ui_test.js                       前端界面自动化测试（Playwright + Edge，38 项）
│   └── bench.py                         接口性能基准脚本（热点/冷查询/混合对比）
└── src/main/
    ├── java/com/zhiyue/library/
    │   ├── annotation/                  @RequireRole、@LogOperation
    │   ├── aspect/OperationLogAspect.java   AOP 操作日志切面
    │   ├── common/                      Result、PageResult、异常处理、分页工具
    │   ├── config/                      AppConfig（根容器）、WebConfig（MVC）、ServletConfig
    │   ├── controller/                  Auth / User / Category / Book / Borrow / Upload / Log / Dashboard /
    │   │                                Fine / Ai / Monitor / Reserve / Notify / Export / ApiNotFound
    │   ├── dto/                         请求体对象（含 BookSaveRequest / CategorySaveRequest）
    │   ├── entity/                      User、Category、Book、BorrowRecord、SysLog、FinePayment、
    │   │                                BookReserve、SysNotify
    │   ├── filter/                      CsrfFilter、SecurityHeadersFilter
    │   ├── interceptor/AuthInterceptor.java 登录 + 角色权限 + 密码变更会话失效拦截器
    │   ├── mapper/                      MyBatis Mapper 接口
    │   ├── service/                     Auth / User / Category / Book / Borrow / Upload / Log / Dashboard / Cache /
    │   │                                LoginAttempt / FinePayment / AlipaySandboxClient / AiAssistant / Monitor
    │   └── util/                        UserContext、参数校验、WebUtils
    ├── resources/
    │   ├── application.properties       数据源、Redis、上传、借阅规则、对外基址配置
    │   ├── secret.properties.example    本地私密配置模板（私密文件不入 git / 不打进 WAR）
    │   ├── logback.xml                  控制台 + 滚动文件日志
    │   └── mapper/*.xml                 8 个 MyBatis 映射文件
    └── webapp/
        ├── index.html                   单页应用入口
        └── assets/
            ├── css/app.css              全部样式（含响应式）
            └── js/api.js / app.js / views-common.js / views.js
```

---

## 四、快速开始

详细步骤见 [`docs/04-部署运行说明.md`](docs/04-部署运行说明.md)，核心步骤如下：

```bash
# 1. 初始化数据库（MySQL 8，root/root）
# 注意：sql/init.sql 含 DROP TABLE，会清空现有库；如已有数据请先 mysqldump 备份
mysql -h127.0.0.1 -uroot -proot --default-character-set=utf8mb4 < sql/init.sql

# 2. 启动 Redis（默认 127.0.0.1:6379，无密码；如未启动系统仍可降级运行）
redis-server --port 6379

# 3. 按需修改 src/main/resources/application.properties（数据库、Redis、上传目录、app.public-base-url）
#    支付宝/AI 密钥放入 Tomcat conf/secret.properties（源码树不保留密钥文件，也不打进 WAR）

# 4. 构建 war
mvn clean package -DskipTests

# 5. 部署到 Tomcat 10.1+（war 改名为 ROOT.war 时访问根路径；不改名则访问 /library/）
cp target/library.war $CATALINA_HOME/webapps/ROOT.war
$CATALINA_HOME/bin/startup.sh      # Windows: startup.bat

# 6. 浏览器访问 http://127.0.0.1:8080/
```

### 演示账号

演示账号为 `admin`、`reader`、`chenxi`、`zhouyu`，初始密码与角色说明见 `sql/02_data.sql` 注释。**仅限本地演示环境使用**：公网 / 生产部署不得导入该初始化脚本，必须重置默认密码并设置 `SECURITY_FORCE_PASSWORD_CHANGE=true` 强制首次登录改密。

> 生产部署安全清单：设置 `DB_USERNAME` / `DB_PASSWORD` / `DB_SSL_MODE=VERIFY_IDENTITY`、`REDIS_PASSWORD`、`FINES_MOCK_ENABLED=false`、`SECURITY_FORCE_PASSWORD_CHANGE=true`、`SESSION_COOKIE_SECURE=true`、`CSRF_STRICT=true`、`CAPTCHA_TEST_KEY=`（置空），并确认 `app.public-base-url` 为对外固定基址。

---

## 五、自动化测试

服务启动后可运行：

```bash
# 单元测试（JUnit 5 + Mockito，无需启动服务）
mvn test

# 接口全流程测试（仅依赖 Python 标准库；建议先执行 sql/init.sql 重置演示数据）
# 注意：e2e 注册用例需要验证码题目，服务端须以 CAPTCHA_TEST_KEY=zhiyue-e2e-local 启动（或 -Dapp.captcha.test-key=zhiyue-e2e-local）；
#       该测试密钥默认关闭，生产环境务必保持为空
python scripts/e2e_test.py http://127.0.0.1:8080

# 界面自动化测试（可选，需要 playwright-core 与本机 Edge/Chrome）
cd scripts && npm install
ZHIYUE_EDGE_PATH="C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe" npm run test:ui
```

最近一次测试结果：**单元测试 47 / 47 通过（2026-12-31 复核后重新执行）；接口测试 126 / 126、界面测试 38 / 38（均为 2026-12-29 回归结果，最新代码部署后需复测）**，详情见 [`docs/06-测试报告.md`](docs/06-测试报告.md)。

---

## 六、提交文档索引

| 文档 | 内容 |
|---|---|
| [`docs/01-系统介绍与功能清单.md`](docs/01-系统介绍与功能清单.md) | 开发背景、解决问题、角色、业务流程、功能清单、架构与技术亮点 |
| [`docs/02-数据库设计文档.md`](docs/02-数据库设计文档.md) | ER 图、8 张表结构、外键与索引、范式说明、初始化数据 |
| [`docs/03-API接口文档.md`](docs/03-API接口文档.md) | 核心 REST 接口的地址、权限、参数、响应示例与错误码（扩展接口见 docs/10） |
| [`docs/04-部署运行说明.md`](docs/04-部署运行说明.md) | 环境要求、部署步骤、目录说明、常见问题排查 |
| [`docs/05-演示视频脚本.md`](docs/05-演示视频脚本.md) | 5~6 分钟演示视频的逐段时间轴、口播文案与录制建议 |
| [`docs/06-测试报告.md`](docs/06-测试报告.md) | 测试范围、用例统计、缺陷记录、结果截图 |
| [`docs/07-需求文档.md`](docs/07-需求文档.md) | 软件需求规格说明书：用户角色、业务流程、65 项功能需求、非功能需求、数据与接口需求、验收标准、需求追踪矩阵 |
| [`docs/08-P1优化记录.md`](docs/08-P1优化记录.md) | 第一批 P1 优化：并发借阅 / 续借、会话权限实时校验、登录限流、日志异步化与清理、Redis SCAN + 熔断、配置治理 |
| [`docs/09-P2优化记录.md`](docs/09-P2优化记录.md) | 第二批 P2 优化：安全响应头与 CSP、封面孤儿文件清理、删除行锁串行化、分页页码上限、上传超限提示动态化 |
| [`docs/10-亮点扩展说明.md`](docs/10-亮点扩展说明.md) | 亮点扩展：逾期罚金支付宝沙箱缴纳（+ 模拟收银台）、AI 图书助手（DeepSeek + 降级）、运行监控、数据大屏、性能基准 |

> Word 提交版：`docs/docx/` 下提供与上述文档对应的 10 份 `.docx`（含封面、页脚页码、ER 图与系统架构图、运行截图与测试截图），可直接打印或按要求提交；其中需求文档另有一份放在 `实训\需求文档.docx` 便于直接取用。如学校提供附件 1/2/3 的 Word 模板，可在此基础上套版。
