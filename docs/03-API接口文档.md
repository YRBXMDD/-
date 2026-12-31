# 附件 3：API 接口文档

## 一、文档说明

| 项 | 说明 |
|---|---|
| 默认服务地址 | `http://127.0.0.1:8080`（以 `ROOT.war` 部署）；若部署为 `library.war` 则为 `http://127.0.0.1:8080/library` |
| 数据格式 | 请求体与响应体均为 `application/json;charset=UTF-8`；上传接口为 `multipart/form-data` |
| 认证方式 | 登录成功后服务端创建 HttpSession，浏览器保存 `JSESSIONID` Cookie；后续请求自动携带该 Cookie。接口可通过 `Set-Cookie` / Cookie 在 Postman、Apifox、curl 中联调 |
| 时间格式 | 日期 `yyyy-MM-dd`；日期时间 `yyyy-MM-dd HH:mm:ss` |
| 金额格式 | 十进制数字，保留两位小数，例如 `39.50` |

### 1.1 统一响应结构

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {}
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| `code` | int | 业务状态码：200 成功；400 业务校验失败；401 未登录 / 会话失效；403 无权限；404 资源不存在；413 上传文件过大；500 服务器内部错误 |
| `message` | string | 提示信息，前端可直接展示 |
| `data` | any | 业务数据；无数据时该字段省略（Jackson `NON_NULL`） |

> HTTP 状态码与 `code` 保持一致（如业务校验失败返回 HTTP 400，未登录返回 HTTP 401，越权返回 HTTP 403）。前端统一读取响应体中的 `code` 与 `message`。

### 1.2 分页响应结构

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "total": 21,
    "page": 1,
    "size": 8,
    "pages": 3,
    "list": []
  }
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| `total` | long | 总记录数 |
| `page` | int | 当前页码（从 1 开始） |
| `size` | int | 每页条数（默认 10，最大 100） |
| `pages` | int | 总页数 |
| `list` | array | 当前页数据 |

### 1.3 枚举值

| 枚举 | 取值 | 说明 |
|---|---|---|
| 用户角色 `role` | `ADMIN` / `READER` | 管理员 / 读者 |
| 用户状态 `status` | `1` / `0` | 启用 / 禁用 |
| 图书状态 `status` | `ON_SHELF` / `OFF_SHELF` | 在架 / 已下架 |
| 借阅状态 `status` | `BORROWED` / `OVERDUE` / `RETURNED` | 借阅中 / 已逾期 / 已归还 |

### 1.4 权限标记说明

- **公开**：无需登录（`POST /api/auth/register`、`POST /api/auth/login`、`GET /api/auth/captcha`，以及支付宝回跳 `GET /api/fines/alipay/return` 与异步通知 `POST /api/fines/alipay/notify`）。
- **登录**：任意已登录用户（读者或管理员）。
- **管理员**：仅 `role = ADMIN` 可访问，读者访问返回 403。

---

## 二、接口总览（核心 29 个；V1.3 扩展接口见附录；预约 / 消息 / 报表导出接口见第十三章）

| # | 模块 | 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|---|---|
| 1 | 认证 | POST | `/api/auth/register` | 公开 | 用户注册 |
| 2 | 认证 | POST | `/api/auth/login` | 公开 | 用户登录 |
| 3 | 认证 | POST | `/api/auth/logout` | 登录 | 退出登录 |
| 4 | 认证 | GET | `/api/auth/me` | 登录 | 获取当前登录用户 |
| 5 | 认证 | PUT | `/api/auth/profile` | 登录 | 修改个人资料 |
| 6 | 认证 | PUT | `/api/auth/password` | 登录 | 修改密码 |
| 7 | 用户 | GET | `/api/users` | 管理员 | 用户分页查询 |
| 8 | 用户 | POST | `/api/users` | 管理员 | 新增用户 |
| 9 | 用户 | PUT | `/api/users/{id}` | 管理员 | 修改用户 |
| 10 | 用户 | DELETE | `/api/users/{id}` | 管理员 | 删除用户 |
| 11 | 用户 | PUT | `/api/users/{id}/password` | 管理员 | 重置用户密码 |
| 12 | 分类 | GET | `/api/categories` | 登录 | 查询全部分类（含图书数量） |
| 13 | 分类 | POST | `/api/categories` | 管理员 | 新增分类 |
| 14 | 分类 | PUT | `/api/categories/{id}` | 管理员 | 修改分类 |
| 15 | 分类 | DELETE | `/api/categories/{id}` | 管理员 | 删除分类 |
| 16 | 图书 | GET | `/api/books` | 登录 | 多条件分页查询图书 |
| 17 | 图书 | GET | `/api/books/hot` | 登录 | 热门图书 |
| 18 | 图书 | GET | `/api/books/{id}` | 登录 | 图书详情 |
| 19 | 图书 | POST | `/api/books` | 管理员 | 新增图书 |
| 20 | 图书 | PUT | `/api/books/{id}` | 管理员 | 修改图书 |
| 21 | 图书 | DELETE | `/api/books/{id}` | 管理员 | 删除图书 |
| 22 | 借阅 | POST | `/api/borrows` | 登录 | 借书 |
| 23 | 借阅 | POST | `/api/borrows/{id}/return` | 登录 | 归还（本人或管理员代还） |
| 24 | 借阅 | POST | `/api/borrows/{id}/renew` | 登录 | 续借（仅本人） |
| 25 | 借阅 | GET | `/api/borrows/my` | 登录 | 我的借阅记录 |
| 26 | 借阅 | GET | `/api/borrows` | 管理员 | 全部借阅记录 |
| 27 | 上传 | POST | `/api/upload/image` | 管理员 | 上传图片（封面） |
| 28 | 监控 | GET | `/api/logs` | 管理员 | 操作日志分页查询 |
| 29 | 看板 | GET | `/api/dashboard/stats` | 登录 | 数据看板统计 |

---

## 三、认证与个人中心

### 3.1 用户注册

- **请求**：`POST /api/auth/register`（公开）
- **请求体**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `username` | string | 是 | 字母开头，字母/数字/下划线，3~20 位 |
| `password` | string | 是 | 6~20 位 |
| `confirmPassword` | string | 是 | 必须与 `password` 一致 |
| `realName` | string | 是 | 2~20 个字符 |
| `phone` | string | 否 | 11 位手机号 |
| `email` | string | 否 | 邮箱地址，≤100 字符 |
| `captcha` | string | 是 | 图形验证码计算结果（先调用 `GET /api/auth/captcha` 获取，5 分钟有效、一次性使用） |

```json
{
  "username": "reader02",
  "password": "123456",
  "confirmPassword": "123456",
  "realName": "张小阅",
  "phone": "13900001111",
  "email": "reader02@example.com",
  "captcha": "12"
}
```

- **响应示例**：

```json
{
  "code": 200,
  "message": "注册成功，请登录",
  "data": {
    "id": 5,
    "username": "reader02",
    "realName": "张小阅",
    "phone": "13900001111",
    "email": "reader02@example.com",
    "role": "READER",
    "status": 1,
    "createdAt": "2026-12-28 10:00:00",
    "updatedAt": "2026-12-28 10:00:00"
  }
}
```

- **常见错误**：`用户名已被注册，请更换一个`（400）、`两次输入的密码不一致`（400）、`密码长度需为 6~20 位`（400）、`用户名需以字母开头，仅包含字母、数字、下划线，长度 3~20 位`（400）、`验证码不正确，请重新输入` / `验证码已失效，请点击图片刷新`（400）。

### 3.2 用户登录

- **请求**：`POST /api/auth/login`（公开）
- **请求体**：`{ "username": "admin", "password": "admin123" }`
- **响应**：成功时返回用户信息（**不包含 password 字段**），并通过 `Set-Cookie` 下发 `JSESSIONID`；登录成功后会先注销旧会话再创建新会话。

```json
{
  "code": 200,
  "message": "登录成功",
  "data": {
    "id": 1,
    "username": "admin",
    "realName": "余融斌",
    "phone": "13800138000",
    "email": "admin@zhiyue.edu.cn",
    "role": "ADMIN",
    "status": 1,
    "createdAt": "2026-06-30 09:10:46",
    "updatedAt": "2026-12-28 09:10:46"
  }
}
```

- **常见错误**：`用户名或密码错误`（400，账号不存在与密码错误使用同一提示）、`账号已被禁用，请联系管理员`（400）、`请输入用户名和密码`（400）、`登录失败次数过多，请 N 分钟后再试`（400，同一用户名 + IP 连续失败 5 次后锁定 10 分钟）。

### 3.3 退出登录

- **请求**：`POST /api/auth/logout`（登录）— 无请求体
- **响应**：`{ "code": 200, "message": "操作成功" }`；服务端销毁 Session，之后访问受保护接口返回 401。

### 3.4 获取当前用户

- **请求**：`GET /api/auth/me`（登录）
- **响应**：`data` 为当前登录用户信息（结构同登录响应的 `data`）。

### 3.5 修改个人资料

- **请求**：`PUT /api/auth/profile`（登录）
- **请求体**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `realName` | string | 是 | 2~20 个字符 |
| `phone` | string | 否 | 11 位手机号 |
| `email` | string | 否 | 邮箱 |

- **响应**：`{ "code": 200, "message": "个人资料已更新", "data": { ...User } }`，同时刷新 Session 中的登录用户信息。

### 3.6 修改密码

- **请求**：`PUT /api/auth/password`（登录）
- **请求体**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `oldPassword` | string | 是 | 原密码 |
| `newPassword` | string | 是 | 新密码，6~20 位，不能与原密码相同 |
| `confirmPassword` | string | 是 | 需与 `newPassword` 一致 |

- **响应**：`{ "code": 200, "message": "密码修改成功" }`
- **常见错误**：`原密码不正确`、`新密码不能与原密码相同`、`两次输入的新密码不一致`（均 400）。

---

### 3.7 获取图形验证码

- **请求**：`GET /api/auth/captcha`（公开；为当前会话生成验证码，有效期 5 分钟且一次性使用）
- **请求参数**：无（可选请求头 `X-Captcha-Test-Key`，仅当服务端配置的测试密钥匹配时额外返回题目文本，供本地自动化回归使用；`app.captcha.test-key` 默认为空，生产必须保持为空）
- **响应示例**：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "image": "data:image/png;base64,iVBORw0KGgo..."
  }
}
```

- **返回字段**：`image` 为算术题 PNG 的 Base64 Data URI，前端直接作为 `<img src>` 展示；启用测试密钥时另含 `question`（如 `"3 + 8 = ?"`）。
- **接口描述**：生成算术图形验证码并把答案写入 Session，注册时随 `captcha` 字段提交校验。

## 四、用户管理（管理员）

### 4.1 用户分页查询

- **请求**：`GET /api/users`
- **查询参数**：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `keyword` | string | 否 | 匹配用户名 / 姓名 / 手机号 |
| `role` | string | 否 | `ADMIN` / `READER` |
| `status` | int | 否 | `1` / `0` |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 10，最大 100 |

- **响应**：`PageResult<User>`，`list` 中每个用户均不含 `password`。

### 4.2 新增用户

- **请求**：`POST /api/users`
- **请求体**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `username` | string | 是 | 3~20 位，字母开头 |
| `password` | string | 是 | 初始密码，6~20 位 |
| `realName` | string | 是 | 2~20 个字符 |
| `phone` / `email` | string | 否 | 格式校验 |
| `role` | string | 否 | 默认 `READER`，可选 `ADMIN` |
| `status` | int | 否 | 默认 1 |

- **响应**：`{ "code": 200, "message": "用户创建成功", "data": { ...User } }`

### 4.3 修改用户

- **请求**：`PUT /api/users/{id}`
- **请求体**：`realName`（必填）、`phone`、`email`、`role`、`status`（字段同新增，不需要 `username` / `password`）
- **业务约束**：不能修改当前登录账号自己的角色，也不能禁用自己。
- **响应**：`{ "code": 200, "message": "用户信息已更新", "data": { ...User } }`

### 4.4 删除用户

- **请求**：`DELETE /api/users/{id}`
- **响应**：`{ "code": 200, "message": "用户已删除" }`
- **常见错误**：`不能删除当前登录账号`（400）、`该用户存在借阅记录，无法删除，建议改为禁用账号`（400）、`用户不存在`（404）。

### 4.5 重置用户密码

- **请求**：`PUT /api/users/{id}/password`
- **请求体**：`{ "password": "newpass123" }`（6~20 位）
- **响应**：`{ "code": 200, "message": "密码已重置" }`

---

## 五、图书分类

### 5.1 查询分类列表

- **请求**：`GET /api/categories`（登录）
- **响应**：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": [
    {
      "id": 1,
      "name": "文学",
      "code": "LIT",
      "description": "中外文学名著、小说、散文与诗歌",
      "sortOrder": 1,
      "createdAt": "2026-12-28 09:10:46",
      "updatedAt": "2026-12-28 09:10:46",
      "bookCount": 6
    }
  ]
}
```

### 5.2 新增分类

- **请求**：`POST /api/categories`（管理员）
- **请求体**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `name` | string | 是 | 2~20 个字符，唯一 |
| `code` | string | 是 | 2~20 位大写字母 / 数字 / 下划线，唯一 |
| `description` | string | 否 | ≤200 字符 |
| `sortOrder` | int | 否 | 默认 0，越小越靠前 |

- **响应**：`{ "code": 200, "message": "分类创建成功", "data": { ...Category } }`
- **常见错误**：`分类名称已存在`、`分类编码已存在`、`分类编码由 2~20 位大写字母、数字或下划线组成`（400）。

### 5.3 修改分类

- **请求**：`PUT /api/categories/{id}`（管理员），请求体同新增。
- **响应**：`{ "code": 200, "message": "分类已更新", "data": { ...Category } }`；同时清理分类与图书相关缓存。

### 5.4 删除分类

- **请求**：`DELETE /api/categories/{id}`（管理员）
- **响应**：`{ "code": 200, "message": "分类已删除" }`
- **常见错误**：`该分类下还有 N 种图书，无法删除`（400）。

---

## 六、图书管理

### 6.1 多条件分页查询图书

- **请求**：`GET /api/books`（登录）
- **查询参数**：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `keyword` | string | 否 | 匹配书名 / 作者 / ISBN / 出版社，≤50 字符 |
| `categoryId` | long | 否 | 分类 ID |
| `status` | string | 否 | `ON_SHELF` / `OFF_SHELF` |
| `availableOnly` | boolean | 否 | `true` 时仅返回“在架且可借库存 > 0”的图书 |
| `sort` | string | 否 | `newest`（默认，最新上架）/ `hot`（借阅热度）/ `title`（书名）/ `stock`（库存优先） |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 10，最大 100 |

- **响应**：`PageResult<Book>`，其中 `Book` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | long | 图书 ID |
| `isbn` | string | ISBN |
| `title` | string | 书名 |
| `author` | string | 作者 |
| `publisher` | string | 出版社 |
| `publishDate` | string | 出版日期 `yyyy-MM-dd` |
| `categoryId` | long | 分类 ID |
| `categoryName` | string | 分类名称（联表查询） |
| `price` | number | 定价 |
| `totalStock` | int | 馆藏总册数 |
| `availableStock` | int | 当前可借册数 |
| `coverUrl` | string | 封面地址（可为空） |
| `description` | string | 简介 |
| `status` | string | `ON_SHELF` / `OFF_SHELF` |
| `borrowCount` | int | 累计借阅次数 |
| `createdAt` / `updatedAt` | string | 时间 |

- **响应示例**：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "total": 21,
    "page": 1,
    "size": 8,
    "pages": 3,
    "list": [
      {
        "id": 5,
        "isbn": "9787111617280",
        "title": "深入理解Java虚拟机（第3版）",
        "author": "周志明",
        "publisher": "机械工业出版社",
        "publishDate": "2019-12-01",
        "categoryId": 2,
        "categoryName": "计算机",
        "price": 129.00,
        "totalStock": 4,
        "availableStock": 3,
        "description": "从内存管理、执行子系统、程序编译与优化、高效并发等角度全面剖析 JVM。",
        "status": "ON_SHELF",
        "borrowCount": 1,
        "createdAt": "2026-12-28 09:10:46",
        "updatedAt": "2026-12-28 09:10:46"
      }
    ]
  }
}
```

> 查询结果会写入 Redis 缓存（key 形如 `library:books:page:...`，TTL 300 秒）；图书写操作与借还操作后自动失效。

### 6.2 热门图书

- **请求**：`GET /api/books/hot?limit=5`（登录）
- **参数**：`limit` 默认 5，范围 1~20。
- **响应**：`data` 为 `Book` 数组，按 `borrowCount` 降序，仅包含在架图书。

### 6.3 图书详情

- **请求**：`GET /api/books/{id}`（登录）
- **响应**：`data` 为 `Book` 对象；不存在返回 404 `图书不存在`。

### 6.4 新增图书

- **请求**：`POST /api/books`（管理员）
- **请求体**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `isbn` | string | 是 | 10~20 位数字 / X / 连字符，唯一 |
| `title` | string | 是 | 1~150 字符 |
| `author` | string | 是 | 1~100 字符 |
| `categoryId` | long | 是 | 必须存在 |
| `publisher` | string | 否 | ≤100 字符 |
| `publishDate` | string | 否 | `yyyy-MM-dd` |
| `price` | number | 否 | 0~99999，默认 0，保留两位小数 |
| `totalStock` | int | 是 | 0~9999 整数 |
| `coverUrl` | string | 否 | 上传接口返回的 `/uploads/...` 地址 |
| `description` | string | 否 | ≤2000 字符 |
| `status` | string | 否 | 默认 `ON_SHELF` |

- **响应**：`{ "code": 200, "message": "图书新增成功", "data": { ...Book } }`，其中 `availableStock = totalStock`、`borrowCount = 0`。
- **常见错误**：`该 ISBN 已存在：xxx`、`请选择有效的图书分类`、`总库存需为 0~9999 的整数`、`价格需在 0~99999 元之间`（400）。

### 6.5 修改图书

- **请求**：`PUT /api/books/{id}`（管理员），请求体字段同新增（`status` 不传则保持原状态）。
- **库存规则**：`在借数量 = 原 totalStock − 原 availableStock`；新的 `totalStock` 不能小于在借数量，否则返回 `总库存不能小于当前借出数量（N 册）`；保存后 `availableStock = 新 totalStock − 在借数量`。
- **响应**：`{ "code": 200, "message": "图书信息已更新", "data": { ...Book } }`

### 6.6 删除图书

- **请求**：`DELETE /api/books/{id}`（管理员）
- **响应**：`{ "code": 200, "message": "图书已删除" }`
- **常见错误**：`该图书存在借阅记录，无法删除，可将其状态改为“已下架”`（400）。

---

## 七、借阅管理

### 7.1 借书

- **请求**：`POST /api/borrows`（登录）；借阅人取自当前登录用户（不是请求参数）。
- **请求体**：`{ "bookId": 8 }`

**业务校验顺序与错误提示**：

| 条件 | 错误提示 |
|---|---|
| 图书不存在 | `图书不存在`（404） |
| 图书已下架 | `《书名》已下架，暂不可借阅`（400） |
| 可借库存为 0 | `《书名》已全部借出，暂时无法借阅`（400） |
| 当前在借（借阅中 + 已逾期）≥ 5 册 | `每位读者最多同时借阅 5 册，请先归还部分图书`（400） |
| 已借同一本书且未归还 | `您已借阅《书名》且尚未归还，请勿重复借阅`（400） |
| 原子扣减库存失败（并发） | `图书库存不足，借阅失败，请稍后重试`（400） |

- **成功响应示例**：

```json
{
  "code": 200,
  "message": "借阅成功",
  "data": {
    "id": 15,
    "userId": 2,
    "bookId": 8,
    "username": "reader",
    "realName": "林小阅",
    "bookTitle": "算法导论（原书第3版）",
    "bookIsbn": "9787111407010",
    "bookAuthor": "Thomas H. Cormen",
    "borrowDate": "2026-12-28",
    "dueDate": "2027-01-27",
    "status": "BORROWED",
    "renewCount": 0,
    "fine": 0.00,
    "overdueDays": 0,
    "createdAt": "2026-12-28 10:05:00",
    "updatedAt": "2026-12-28 10:05:00"
  }
}
```

### 7.2 归还图书

- **请求**：`POST /api/borrows/{id}/return`（登录；借阅人本人或管理员）
- **请求体**：无
- **说明**：状态为 `RETURNED` 的记录不可重复归还；逾期天数按归还日期与应还日期差值计算，`fine = 逾期天数 × 0.50`；归还后图书 `availableStock + 1`。
- **成功响应**：`{ "code": 200, "message": "归还成功", "data": { ...BorrowRecord（status=RETURNED，含 returnDate、fine、overdueDays） } }`
- **响应示例（逾期记录）**：

```json
{
  "code": 200,
  "message": "归还成功",
  "data": {
    "id": 3,
    "userId": 2,
    "bookId": 2,
    "username": "reader",
    "realName": "林小阅",
    "bookTitle": "百年孤独",
    "borrowDate": "2026-11-22",
    "dueDate": "2026-12-22",
    "returnDate": "2026-12-28",
    "status": "RETURNED",
    "renewCount": 0,
    "fine": 3.00,
    "remark": "逾期 6 天，罚金 3.00 元",
    "overdueDays": 6
  }
}
```

- **常见错误**：`无权归还他人借阅的图书`（403）、`该借阅记录已归还，请勿重复操作`（400）、`借阅记录不存在`（404）。

### 7.3 续借图书

- **请求**：`POST /api/borrows/{id}/renew`（登录，仅借阅人本人）
- **请求体**：无
- **规则**：未归还、未逾期（当前日期 ≤ 应还日期）、`renewCount < 1`；成功后 `dueDate + 15 天`、`renewCount + 1`。
- **成功响应**：`{ "code": 200, "message": "续借成功", "data": { ...BorrowRecord } }`
- **常见错误**：`只能续借自己的借阅记录`（403）、`已归还的图书无需续借`、`每本图书最多续借 1 次`、`图书已逾期，无法续借，请先归还`（400）。

### 7.4 我的借阅记录

- **请求**：`GET /api/borrows/my`（登录）
- **查询参数**：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `keyword` | string | 否 | 匹配书名 / ISBN |
| `status` | string | 否 | `BORROWED` / `OVERDUE` / `RETURNED` |
| `page` / `size` | int | 否 | 分页，默认 1 / 10 |

- **响应**：`PageResult<BorrowRecord>`，仅返回当前登录用户本人的记录，按借阅时间倒序。字段除 7.1 示例中的联表字段（`bookTitle`、`bookAuthor`、`bookIsbn`、`bookCover`）外，还包含派生字段 `overdueDays`（未归还按今天计算，已归还按归还日期计算）。

### 7.5 全部借阅记录（管理员）

- **请求**：`GET /api/borrows`（管理员）
- **查询参数**：`keyword`（读者账号 / 姓名 / 书名 / ISBN）、`status`、`page`、`size`
- **响应**：`PageResult<BorrowRecord>`，包含读者 `username`、`realName` 与图书 `bookTitle`、`bookIsbn` 等联表字段。

---

## 八、文件上传

### 8.1 上传图片

- **请求**：`POST /api/upload/image`（管理员）
- **Content-Type**：`multipart/form-data`
- **表单字段**：`file`（图片文件）
- **限制**：
  - 单文件 ≤ 5MB（超出返回 413 `上传文件过大，单个文件不能超过 5MB`）；
  - 扩展名仅允许 `jpg / jpeg / png / gif / webp`；
  - Content-Type 必须以 `image/` 开头；
  - 校验文件头魔数（PNG / JPEG / GIF / WEBP），伪造扩展名返回 400 `图片文件内容与扩展名不匹配，请更换图片`。
- **存储**：`${app.upload-dir}/yyyyMM/{uuid}.{ext}`，通过 `/uploads/**` 静态映射访问。
- **成功响应**：

```json
{
  "code": 200,
  "message": "上传成功",
  "data": {
    "url": "/uploads/202612/6f1c2a9b8d7e4f3a9c0b1d2e3f4a5b6c.png",
    "filename": "6f1c2a9b8d7e4f3a9c0b1d2e3f4a5b6c.png",
    "originalName": "cover.png",
    "size": 68
  }
}
```

- **使用方式**：将返回的 `url` 写入图书的 `coverUrl` 字段（新增或编辑图书接口），前端通过 `/uploads/...` 访问封面。

---

## 九、系统监控（操作日志）

### 9.1 日志分页查询

- **请求**：`GET /api/logs`（管理员）
- **查询参数**：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `keyword` | string | 否 | 匹配操作人 / 模块 / 动作 / 请求地址 / IP |
| `success` | int | 否 | `1` 成功 / `0` 失败 |
| `dateFrom` | string | 否 | 开始日期 `yyyy-MM-dd` |
| `dateTo` | string | 否 | 结束日期 `yyyy-MM-dd`（含当天） |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 10 |

- **响应**：`PageResult<SysLog>`，按时间倒序（id 倒序）：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "total": 128,
    "page": 1,
    "size": 12,
    "pages": 11,
    "list": [
      {
        "id": 3,
        "userId": 1,
        "username": "admin",
        "module": "图书管理",
        "action": "多条件分页查询图书",
        "method": "com.zhiyue.library.controller.BookController.list",
        "requestUri": "/api/books",
        "httpMethod": "GET",
        "params": "[null,null,null,null,null,1,2]",
        "ip": "127.0.0.1",
        "durationMs": 459,
        "success": 1,
        "createdAt": "2026-12-28 09:28:52"
      },
      {
        "id": 2,
        "userId": null,
        "username": "admin",
        "module": "认证管理",
        "action": "用户登录",
        "method": "com.zhiyue.library.controller.AuthController.login",
        "requestUri": "/api/auth/login",
        "httpMethod": "POST",
        "params": "[{\"username\":\"admin\",\"password\":\"******\"}]",
        "ip": "127.0.0.1",
        "durationMs": 94,
        "success": 1,
        "createdAt": "2026-12-28 09:28:52"
      }
    ]
  }
}
```

- **说明**：日志由 AOP 自动产生并经线程池异步写入（请求返回不等待日志落库），无需手动写入；为避免“查日志”动作刷屏，`GET /api/logs` 本身不记录日志。登录、注册、借还、权限拒绝、业务失败等均会被记录（`success = 0` 且带 `errorMsg`）。日志中的 `password / oldPassword / newPassword / confirmPassword / phone / email` 字段统一脱敏为 `******`；历史日志默认保留 90 天，每天 03:30 自动清理超期记录。

---

## 十、数据看板

### 10.1 获取看板统计

- **请求**：`GET /api/dashboard/stats`（登录）
- **响应结构**：

| 字段 | 类型 | 说明 |
|---|---|---|
| `overview` | object | 全局指标：`bookTitles`（图书种数）、`totalStock`（馆藏总册）、`availableStock`（可借册数）、`userCount`（用户数）、`borrowedCount`（借阅中数量）、`overdueCount`（逾期数量）、`activeBorrows`（当前借出 = 借阅中 + 逾期）、`todayBorrows`（今日借阅）、`totalBorrows`（历史累计借阅） |
| `categoryStats` | array | `[{ "name": "文学", "value": 6 }, ...]` 分类图书种数分布 |
| `monthlyTrend` | array | 近 6 个月（含本月）趋势：`[{ "month": "2026-07", "borrows": 1, "returns": 0 }, ...]` |
| `hotBooks` | array | 热门图书 TOP5（`Book` 数组，按借阅次数降序） |
| `recentBorrows` | array | 最近 6 条借阅动态；管理员看到全部读者，读者仅看到本人记录 |
| `my` | object | 当前用户个人统计：`active`（当前借阅）、`overdue`（逾期未还）、`returned`（已归还）、`total`（历史总数） |

- **响应示例（节选）**：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "overview": {
      "bookTitles": 21,
      "totalStock": 75,
      "availableStock": 68,
      "userCount": 4,
      "borrowedCount": 4,
      "overdueCount": 3,
      "activeBorrows": 7,
      "todayBorrows": 0,
      "totalBorrows": 14
    },
    "categoryStats": [
      { "name": "文学", "value": 6 },
      { "name": "计算机", "value": 6 }
    ],
    "monthlyTrend": [
      { "month": "2026-07", "borrows": 1, "returns": 0 },
      { "month": "2026-08", "borrows": 1, "returns": 1 }
    ],
    "hotBooks": [],
    "recentBorrows": [],
    "my": { "active": 3, "overdue": 1, "returned": 5, "total": 9 }
  }
}
```

> 全局统计部分缓存到 Redis（`library:dashboard:stats`，TTL 60 秒），`my` 与读者版 `recentBorrows` 实时查询。

---

## 十一、错误码与通用错误

| HTTP / code | 含义 | 典型场景 |
|---|---|---|
| 200 | 成功 | — |
| 400 | 业务校验失败 | 表单校验、重复借阅、超过借阅上限、库存不足、已归还重复归还等 |
| 401 | 未登录 / 会话失效 | 未携带 Cookie、退出后访问、会话过期，或账号在会话期间被禁用 / 删除（每次请求实时校验账号状态）；响应 `{ "code": 401, "message": "登录状态已失效，请重新登录" }` 或 `{ "code": 401, "message": "账号已被禁用或不存在，请重新登录" }` |
| 403 | 无权限 | 读者访问管理员接口、归还 / 续借他人记录；响应 `{ "code": 403, "message": "无权访问该功能" }` |
| 404 | 资源不存在 | 图书 / 用户 / 分类 / 借阅记录不存在 |
| 409 | 业务状态冲突 | 保留状态码（当前业务冲突主要以 400 返回） |
| 413 | 上传文件过大 | 单文件超过 5MB |
| 429 | 请求过于频繁 | 支付宝回跳/通知回调限流（每分钟 20 次）等 |
| 500 | 服务器内部错误 | 未捕获异常，响应 `{ "code": 500, "message": "服务器内部错误，请稍后重试" }`，详细堆栈写入服务端日志 |

通用错误示例：

```json
{ "code": 400, "message": "请求参数格式不正确" }
```

```json
{ "code": 401, "message": "登录状态已失效，请重新登录" }
```

```json
{ "code": 403, "message": "无权访问该功能" }
```

---

## 十二、联调示例（curl / Postman）

```bash
# 1. 登录并保存 Cookie（-c 写入、-b 携带）
curl -c cookie.txt -H "Content-Type: application/json" \
     -d '{"username":"admin","password":"admin123"}' \
     http://127.0.0.1:8080/api/auth/login

# 2. 多条件分页查询图书
curl -b cookie.txt "http://127.0.0.1:8080/api/books?keyword=Java&categoryId=2&availableOnly=true&sort=hot&page=1&size=8"

# 3. 上传封面（multipart/form-data）
curl -b cookie.txt -F "file=@cover.png" http://127.0.0.1:8080/api/upload/image

# 4. 查询操作日志
curl -b cookie.txt "http://127.0.0.1:8080/api/logs?success=1&page=1&size=5"

# 5. 退出登录
curl -b cookie.txt -X POST -H "Content-Type: application/json" -d '{}' \
     http://127.0.0.1:8080/api/auth/logout
```

**Postman / Apifox 使用提示**：

1. 先调用登录接口，工具会自动保存 `JSESSIONID` Cookie；
2. 上传接口 Body 选择 `form-data`，key 为 `file`，类型选择 File；
3. 测试读者与管理员权限差异时，可分别建立两个环境（或两个 Cookie 会话）分别登录 `reader` 与 `admin`；
4. 完整的自动化联调用例见项目 `scripts/e2e_test.py`（129 项断言，覆盖全部 29 个核心接口及 V1.3 扩展流程，并包含并发借阅 / 续借、会话权限实时生效、登录限流等场景）。

---

## 十三、预约、消息与报表导出接口

> 以下接口为 V1.3 新增的读者服务与管理辅助接口，均需登录（导出接口仅管理员）；响应沿用统一 `Result` 结构与分页结构。

### 13.1 预约图书

- **接口地址**：`POST /api/reserves`
- **请求方式**：POST（登录）
- **请求参数**：

```json
{ "bookId": 1 }
```

- **响应参数**：`data` 为新建预约对象（`id、userId、bookId、status=WAITING、createdAt、expiresAt、bookTitle、bookIsbn、bookAuthor、bookCover`）；`expiresAt` 为 7 天后。
- **接口描述**：图书无在架可借库存时可预约。校验图书在架且可借库存为 0、当前用户未在借该书、在借册数未达上限（默认 5 册）且无重复有效预约；同一用户对同一本书仅允许一条 WAITING 预约。典型错误：`当前有可借库存，请直接借阅`、`您当前已借阅《…》，归还前无需预约`、`您已预约该书，请等待到书通知`（400）。

### 13.2 我的预约

- **接口地址**：`GET /api/reserves/my`
- **请求方式**：GET（登录）
- **请求参数**：无
- **响应参数**：`data` 为当前用户最近 50 条预约记录数组（含 `status`：`WAITING / FULFILLED / CANCELLED / EXPIRED` 及图书信息）。
- **接口描述**：按预约 ID 倒序返回本人预约记录。

### 13.3 全部预约（管理员）

- **接口地址**：`GET /api/reserves`
- **请求方式**：GET（管理员，读者返回 403）
- **请求参数**：无
- **响应参数**：`data` 为全部用户最近 100 条预约记录数组（含预约人 `username / realName`）。
- **接口描述**：管理员查看预约队列与履约情况。

### 13.4 取消预约

- **接口地址**：`DELETE /api/reserves/{id}`
- **请求方式**：DELETE（登录；仅本人预约或管理员）
- **请求参数**：路径参数 `id`（预约 ID）
- **响应参数**：`data` 为 `null`，`message = "预约已取消"`。
- **接口描述**：仅 `WAITING` 状态可取消，状态更新为 `CANCELLED`；非本人且非管理员返回 403。

### 13.5 我的消息

- **接口地址**：`GET /api/notices/my`
- **请求方式**：GET（登录）
- **请求参数**：无
- **响应参数**：`data` 为最近 50 条消息数组：`id、userId、borrowRecordId、reserveId、type（DUE_SOON / OVERDUE / RESERVE_READY）、title、content、isRead（0/1）、createdAt`。
- **接口描述**：返回当前用户的消息中心列表，按 ID 倒序。

### 13.6 未读消息数

- **接口地址**：`GET /api/notices/unread-count`
- **请求方式**：GET（登录）
- **请求参数**：无
- **响应参数**：`{ "data": { "count": 2 } }`
- **接口描述**：返回当前用户未读消息数量，用于侧边栏角标。

### 13.7 标记单条消息已读

- **接口地址**：`PUT /api/notices/{id}/read`
- **请求方式**：PUT（登录）
- **请求参数**：路径参数 `id`（消息 ID）；请求体为空 JSON `{}`
- **响应参数**：`data` 为 `null`，`message = "已标记为已读"`。
- **接口描述**：仅能将本人消息置为已读；消息不存在或不属于当前用户返回 404。

### 13.8 全部消息标记已读

- **接口地址**：`PUT /api/notices/read-all`
- **请求方式**：PUT（登录）
- **请求参数**：请求体为空 JSON `{}`
- **响应参数**：`data` 为 `null`，`message = "已全部标记为已读"`。
- **接口描述**：将当前用户所有未读消息置为已读。

### 13.9 导出图书清单

- **接口地址**：`GET /api/export/books`
- **请求方式**：GET（管理员）
- **请求参数**：无
- **响应参数**：不是 JSON，返回 `text/csv;charset=UTF-8` 附件（UTF-8 BOM），文件名 `books-yyyy-MM-dd.csv`；列：ID、ISBN、书名、作者、分类、出版社、出版日期、定价、总库存、可借库存、累计借阅、状态、封面地址。
- **接口描述**：导出全部图书清单；字段值做 CSV 转义并以单引号中和以 `= + - @` 开头的公式注入内容。

### 13.10 导出借阅记录

- **接口地址**：`GET /api/export/borrows`
- **请求方式**：GET（管理员）
- **请求参数**：无
- **响应参数**：CSV 附件 `borrows-yyyy-MM-dd.csv`；列：ID、借阅人账号、姓名、书名、ISBN、借出日期、应还日期、归还日期、状态、续借次数、罚金（元）、备注。
- **接口描述**：导出全部借阅记录（含已归还与在借）。

### 13.11 导出罚金缴费单

- **接口地址**：`GET /api/export/fines`
- **请求方式**：GET（管理员）
- **请求参数**：无
- **响应参数**：CSV 附件 `fines-yyyy-MM-dd.csv`；列：ID、商户订单号、用户账号、姓名、书名、金额（元）、渠道、状态、交易号、支付时间、创建时间。
- **接口描述**：导出全部罚金缴费单（含 MOCK 与支付宝沙箱渠道）。

---

## 附录：V1.3 亮点扩展接口（详见 docs/10-亮点扩展说明.md）

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/fines/{recordId}/pay` | 登录（本人记录） | 创建/复用逾期罚金缴费单，返回 outTradeNo、amount、channel、mock、payUrl |
| POST | `/api/fines/mock-confirm` | 登录（本人订单） | 本地模拟收银台确认支付（MOCK 渠道，幂等） |
| GET | `/api/fines/my` | 登录 | 我的缴费记录 |
| GET | `/api/fines/alipay/return` | 公开 | 支付宝同步回跳：校验并主动查单确认后 302 回前端 |
| POST | `/api/fines/alipay/notify` | 公开 | 支付宝异步通知（可选，以主动查单结果为准） |
| POST | `/api/ai/chat` | 登录 | AI 图书助手问答，body `{message}`；返回 answer、source(AI/FALLBACK)、books |
| GET | `/api/monitor/overview` | 管理员 | 基于 AOP 日志的运行监控：调用量、成功率、耗时、逐小时趋势、模块分布、慢操作、罚金收入 |
