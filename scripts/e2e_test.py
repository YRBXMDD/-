# -*- coding: utf-8 -*-
"""
知阅图书借阅管理系统 - 接口全流程自动化测试
运行前提：MySQL、Redis、Tomcat 已启动，演示数据已导入，服务地址默认 http://127.0.0.1:8080
用法：python scripts/e2e_test.py
"""
import json
import os
import sys
import time
import threading
import urllib.request
import urllib.parse
import urllib.error
import http.cookiejar
from datetime import date, datetime

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080"
PASS = 0
FAIL = 0
FAILURES = []


def check(name, cond, detail=""):
    global PASS, FAIL
    if cond:
        PASS += 1
        print("[PASS] " + name)
    else:
        FAIL += 1
        FAILURES.append(name + (" -> " + str(detail) if detail else ""))
        print("[FAIL] " + name + (" -> " + str(detail) if detail else ""))


class Client:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.cookie_header = None

    def clone_session(self):
        """克隆当前会话 Cookie，用于并发请求测试"""
        clone = Client()
        if self.cookie_header:
            clone.cookie_header = self.cookie_header
        else:
            for c in self.jar:
                if c.name == "JSESSIONID":
                    clone.cookie_header = "JSESSIONID=" + c.value
                    break
        return clone

    def call(self, method, path, params=None, body=None, raw_body=None, content_type=None, extra_headers=None):
        url = BASE + path
        if params:
            clean = {k: v for k, v in params.items() if v is not None and v != ""}
            if clean:
                url += "?" + urllib.parse.urlencode(clean)
        data = None
        headers = dict(extra_headers or {})
        if self.cookie_header:
            headers["Cookie"] = self.cookie_header
        if raw_body is not None:
            data = raw_body
            headers["Content-Type"] = content_type
        elif body is not None:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json;charset=UTF-8"
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with self.opener.open(req, timeout=20) as resp:
                text = resp.read().decode("utf-8")
                try:
                    return resp.status, json.loads(text)
                except Exception:
                    return resp.status, text
        except urllib.error.HTTPError as e:
            text = e.read().decode("utf-8", errors="replace")
            try:
                return e.code, json.loads(text)
            except Exception:
                return e.code, text

    def upload(self, path, filename, content, content_type):
        boundary = "----ZhiyueBoundary" + str(int(time.time() * 1000))
        parts = []
        parts.append(("--" + boundary + "\r\n").encode())
        parts.append(('Content-Disposition: form-data; name="file"; filename="' + filename + '"\r\n').encode("utf-8"))
        parts.append(("Content-Type: " + content_type + "\r\n\r\n").encode())
        parts.append(content)
        parts.append(("\r\n--" + boundary + "--\r\n").encode())
        return self.call("POST", path, raw_body=b"".join(parts),
                         content_type="multipart/form-data; boundary=" + boundary)


def ok(resp):
    return resp[0] == 200 and isinstance(resp[1], dict) and resp[1].get("code") == 200


def msg(resp):
    return resp[1].get("message") if isinstance(resp[1], dict) else str(resp[1])[:120]


# 服务端需以 CAPTCHA_TEST_KEY=zhiyue-e2e-local（或 -Dapp.captcha.test-key=zhiyue-e2e-local）启动，
# 验证码接口才会返回题目文本；该测试密钥默认关闭，生产/公网部署必须保持为空。
CAPTCHA_TEST_KEY = os.environ.get("ZHIYUE_CAPTCHA_TEST_KEY", "zhiyue-e2e-local")


def register_with_captcha(client, payload):
    """先获取图形验证码题目，计算答案后提交注册（测试密钥仅本地演示环境有效）"""
    import re
    cap = client.call("GET", "/api/auth/captcha",
                      extra_headers={"X-Captcha-Test-Key": CAPTCHA_TEST_KEY})
    if not ok(cap):
        return cap
    question = cap[1]["data"].get("question", "")
    if not question:
        print("[WARN] 验证码接口未返回题目：请确认服务端已设置 CAPTCHA_TEST_KEY=" + CAPTCHA_TEST_KEY)
    match = re.match(r"(\d+)\s*\+\s*(\d+)", question)
    body = dict(payload)
    body["captcha"] = str(int(match.group(1)) + int(match.group(2))) if match else ""
    return client.call("POST", "/api/auth/register", body=body)


def add_days(d, n):
    y, m, dd = [int(x) for x in d.split("-")]
    from datetime import timedelta
    return (date(y, m, dd) + timedelta(days=n)).isoformat()



def run_concurrent(clients, method, path, body=None):
    """使用 Barrier 让多个客户端尽可能同时发起请求，返回 [(status, json), ...]"""
    barrier = threading.Barrier(len(clients))
    results = [None] * len(clients)

    def worker(idx, client):
        barrier.wait()
        results[idx] = client.call(method, path, body=body)

    threads = [threading.Thread(target=worker, args=(i, c)) for i, c in enumerate(clients)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    return results


# 1x1 PNG
PNG_BYTES = bytes.fromhex(
    "89504e470d0a1a0a0000000d4948445200000001000000010802000000907753de"
    "0000000c49444154789c6378b2bf1d0004b5022be58763900000000049454e44ae426082"
)

anon = Client()
reader = Client()
admin = Client()
guest = Client()

print("=" * 60)
print("知阅图书借阅管理系统 · 接口全流程测试")
print("服务地址：" + BASE + "，时间：" + datetime.now().strftime("%Y-%m-%d %H:%M:%S"))
print("=" * 60)

# ============ 一、未登录拦截 ============
print("\n[一] 未登录访问控制")
r = anon.call("GET", "/api/books")
check("未登录访问 /api/books 返回 401", r[0] == 401 and r[1].get("code") == 401, r)
r = anon.call("GET", "/api/dashboard/stats")
check("未登录访问数据看板返回 401", r[0] == 401, r)
r = anon.call("GET", "/api/auth/me")
check("未登录访问 /api/auth/me 返回 401", r[0] == 401, r)

# ============ 二、登录与密码加密 ============
print("\n[二] 登录与账号安全")
r = admin.call("POST", "/api/auth/login", body={"username": "admin", "password": "wrong-password"})
check("错误密码登录失败", r[0] == 400 and "用户名或密码错误" in msg(r), r)
r = admin.call("POST", "/api/auth/login", body={"username": "admin", "password": "admin123"})
check("管理员 admin 登录成功", ok(r) and r[1]["data"]["role"] == "ADMIN", r)
check("登录响应不包含密码字段", "password" not in r[1]["data"], r[1].get("data"))
r = reader.call("POST", "/api/auth/login", body={"username": "reader", "password": "123456"})
check("读者 reader 登录成功", ok(r) and r[1]["data"]["role"] == "READER", r)
r = anon.call("POST", "/api/auth/login", body={"username": "zhouyu", "password": "123456"})
check("被禁用账号无法登录", r[0] == 400 and "禁用" in msg(r), r)
r = anon.call("POST", "/api/auth/login", body={"username": "reader", "password": "123456"})
r2 = anon.call("GET", "/api/auth/me")
check("登录后 /api/auth/me 返回当前用户", ok(r2) and r2[1]["data"]["username"] == "reader", r2)

# ============ 三、RBAC 权限控制 ============
print("\n[三] RBAC 角色权限控制")
for path in ["/api/users", "/api/logs", "/api/borrows"]:
    r = reader.call("GET", path)
    check("读者访问 " + path + " 返回 403", r[0] == 403, r)
r = reader.call("POST", "/api/books", body={"title": "越权图书"})
check("读者新增图书返回 403", r[0] == 403, r)
r = reader.call("DELETE", "/api/books/1")
check("读者删除图书返回 403", r[0] == 403, r)
r = reader.call("POST", "/api/categories", body={"name": "越权分类", "code": "HACK"})
check("读者新增分类返回 403", r[0] == 403, r)
r = reader.call("POST", "/api/upload/image")
check("读者上传图片返回 403", r[0] == 403, r)

# ============ 四、多条件查询与分页 ============
print("\n[四] 多条件查询与分页")
r = reader.call("GET", "/api/books", params={"page": 1, "size": 5})
d = r[1]["data"]
check("图书分页第 1 页返回 5 条", ok(r) and len(d["list"]) == 5 and d["total"] >= 21, d.get("total"))
check("分页总页数计算正确", d["pages"] == (d["total"] + 4) // 5, d.get("pages"))
first_ids = [b["id"] for b in d["list"]]
r2 = reader.call("GET", "/api/books", params={"page": 2, "size": 5})
second_ids = [b["id"] for b in r2[1]["data"]["list"]]
check("第 2 页数据与第 1 页不重复", ok(r2) and not set(first_ids) & set(second_ids))
r = reader.call("GET", "/api/books", params={"keyword": "Java"})
check("关键词检索（Java）命中且相关", ok(r) and r[1]["data"]["total"] >= 1 and
      all("java" in (b["title"] + b["author"] + b["isbn"] + (b["publisher"] or "")).lower() for b in r[1]["data"]["list"]),
      r[1]["data"]["total"] if ok(r) else r)
r = reader.call("GET", "/api/books", params={"keyword": "Java", "categoryId": 2})
check("关键词 + 分类组合查询", ok(r) and all(b["categoryId"] == 2 for b in r[1]["data"]["list"]), r)
r = reader.call("GET", "/api/books", params={"categoryId": 3, "size": 20})
check("按分类筛选（历史）结果全部属于该分类", ok(r) and r[1]["data"]["total"] >= 6 and
      all(b["categoryName"] == "历史" for b in r[1]["data"]["list"]), r[1]["data"]["total"])
r = reader.call("GET", "/api/books", params={"status": "OFF_SHELF", "size": 20})
check("按状态筛选（已下架）", ok(r) and all(b["status"] == "OFF_SHELF" for b in r[1]["data"]["list"]), r)
r = reader.call("GET", "/api/books", params={"availableOnly": "true", "size": 50})
check("仅看可借筛选", ok(r) and all(b["availableStock"] > 0 and b["status"] == "ON_SHELF" for b in r[1]["data"]["list"]), r)
r = reader.call("GET", "/api/books", params={"sort": "title", "size": 20})
titles = [b["title"] for b in r[1]["data"]["list"]]
check("按书名排序生效", ok(r) and titles == sorted(titles), titles[:3])
r = reader.call("GET", "/api/books", params={"sort": "hot", "size": 5})
counts = [b["borrowCount"] for b in r[1]["data"]["list"]]
check("按借阅热度排序生效", ok(r) and counts == sorted(counts, reverse=True), counts)
r = reader.call("GET", "/api/books", params={"keyword": "__not_exists_xyz__"})
check("无结果查询返回空列表", ok(r) and r[1]["data"]["total"] == 0 and r[1]["data"]["list"] == [], r)

# ============ 五、借阅核心业务流程 ============
print("\n[五] 借阅核心业务流程（借书 / 续借 / 归还 / 逾期罚金 / 上限）")

# 5.1 逾期记录续借应被拒绝，归还时计算罚金
r = reader.call("GET", "/api/borrows/my", params={"status": "OVERDUE", "size": 50})
check("查询我的逾期借阅记录", ok(r) and len(r[1]["data"]["list"]) >= 1, r)
overdue = r[1]["data"]["list"][0] if ok(r) and r[1]["data"]["list"] else None
if overdue:
    r = reader.call("POST", "/api/borrows/%d/renew" % overdue["id"])
    check("逾期图书不允许续借", r[0] == 400 and "逾期" in msg(r), r)
    book_before = reader.call("GET", "/api/books/%d" % overdue["bookId"])[1]["data"]
    r = reader.call("POST", "/api/borrows/%d/return" % overdue["id"])
    if ok(r):
        rec = r[1]["data"]
        expected_fine = round(rec["overdueDays"] * 0.5, 2)
        check("归还逾期图书成功并计算罚金（逾期 %d 天，罚金 %.2f）" % (rec["overdueDays"], rec["fine"]),
              rec["status"] == "RETURNED" and abs(float(rec["fine"]) - expected_fine) < 0.001 and rec["fine"] > 0,
              rec)
        book_after = reader.call("GET", "/api/books/%d" % overdue["bookId"])[1]["data"]
        check("归还后图书可借库存 +1", book_after["availableStock"] == book_before["availableStock"] + 1,
              (book_before["availableStock"], book_after["availableStock"]))
        r = reader.call("POST", "/api/borrows/%d/return" % overdue["id"])
        check("重复归还同一记录被拒绝", r[0] == 400, r)
    else:
        check("归还逾期图书成功", False, r)

# 5.2 统计当前在借册数
active = []
for st in ("BORROWED", "OVERDUE"):
    rr = reader.call("GET", "/api/borrows/my", params={"status": st, "size": 100})
    active.extend(rr[1]["data"]["list"])
active_book_ids = {x["bookId"] for x in active}
need = 5 - len(active)
r = reader.call("GET", "/api/books", params={"availableOnly": "true", "size": 100})
candidates = [b for b in r[1]["data"]["list"] if b["id"] not in active_book_ids]
borrowed = []
if need > 0:
    for b in candidates[:need]:
        before = b["availableStock"]
        rr = reader.call("POST", "/api/borrows", body={"bookId": b["id"]})
        if ok(rr):
            rec = rr[1]["data"]
            borrowed.append(rec)
            after = reader.call("GET", "/api/books/%d" % b["id"])[1]["data"]
            if len(borrowed) == 1 and (len(active) + 1) < 5:
                check("借书成功：库存 -1、借阅次数 +1", after["availableStock"] == before - 1 and
                      after["borrowCount"] == b["borrowCount"] + 1, (before, after["availableStock"]))
                check("借期 30 天（应还日期 = 借出日期 + 30 天）",
                      rec["dueDate"] == add_days(rec["borrowDate"], 30) and rec["status"] == "BORROWED", rec)
                # 未达借阅上限时，测试同一本书重复借阅
                dup = reader.call("POST", "/api/borrows", body={"bookId": b["id"]})
                check("同一本书未归还时不能重复借阅", dup[0] == 400 and "重复借阅" in msg(dup), dup)
        else:
            check("借阅图书《%s》" % b["title"], False, rr)
    # 达到上限后再借
    if len(borrowed) == need and len(candidates) > need:
        extra = candidates[need]
        r = reader.call("POST", "/api/borrows", body={"bookId": extra["id"]})
        check("超过最大借阅册数（5 册）被拒绝", r[0] == 400 and "最多同时借阅" in msg(r), r)
        # 失败后库存不应变化（事务/校验正确）
        after = reader.call("GET", "/api/books/%d" % extra["id"])[1]["data"]
        check("借阅失败不扣减库存", after["availableStock"] == extra["availableStock"])
    else:
        check("借阅上限测试（当前在借 %d 册，需新借 %d 册）" % (len(active), need), len(borrowed) == need,
              (len(active), need, len(borrowed)))
else:
    check("借阅上限准备：当前在借册数未超过 5", False, len(active))

# 5.3 续借
if borrowed:
    rec0 = borrowed[0]
    rr = reader.call("POST", "/api/borrows/%d/renew" % rec0["id"])
    if ok(rr):
        renewed = rr[1]["data"]
        check("续借成功：应还日期 +15 天、续借次数 +1",
              renewed["dueDate"] == add_days(rec0["dueDate"], 15) and renewed["renewCount"] == 1, renewed)
        rr2 = reader.call("POST", "/api/borrows/%d/renew" % rec0["id"])
        check("超过最大续借次数（1 次）被拒绝", rr2[0] == 400 and "最多续借" in msg(rr2), rr2)
    else:
        check("续借成功", False, rr)

# 5.4 并发续借：同一记录同时续借两次，仅允许一次成功
if len(borrowed) >= 2:
    rec1 = borrowed[1]
    results = run_concurrent([reader.clone_session(), reader.clone_session()], "POST", "/api/borrows/%d/renew" % rec1["id"])
    codes = sorted(x[0] for x in results)
    check("并发续借仅一次成功（另一请求被拒绝）", codes == [200, 400], [(x[0], msg(x)) for x in results])
    rr = reader.call("GET", "/api/borrows/my", params={"keyword": rec1["bookTitle"], "size": 50})
    rows = rr[1]["data"]["list"] if ok(rr) else []
    final = [x for x in rows if x["id"] == rec1["id"]]
    check("并发续借后续借次数最终为 1 且应还日期只延长一次",
          len(final) == 1 and final[0]["renewCount"] == 1 and final[0]["dueDate"] == add_days(rec1["dueDate"], 15), final[:1])
else:
    check("并发续借测试准备（在借记录不足 2 条）", False, len(borrowed))

# 5.5 归还
for rec in borrowed:
    before = reader.call("GET", "/api/books/%d" % rec["bookId"])[1]["data"]
    rr = reader.call("POST", "/api/borrows/%d/return" % rec["id"])
    if ok(rr):
        after = reader.call("GET", "/api/books/%d" % rec["bookId"])[1]["data"]
        check("归还《%s》成功且库存恢复" % rec["bookTitle"], rr[1]["data"]["status"] == "RETURNED" and
              after["availableStock"] == before["availableStock"] + 1, rr)
    else:
        check("归还《%s》" % rec["bookTitle"], False, rr)

# 5.6 并发重复借阅：同一用户同时借同一本书，只允许成功一次，库存只扣 1（动态选取可借图书，不依赖固定 ID）
avail = reader.call("GET", "/api/books", params={"availableOnly": "true", "size": 100})[1]["data"]["list"]
candidate = next((b for b in avail if b["id"] not in active_book_ids and b["availableStock"] > 1), None)
check("并发借阅测试准备：存在可借图书", candidate is not None)
if candidate:
    concurrent_book_id = candidate["id"]
    book1_before = reader.call("GET", "/api/books/%d" % concurrent_book_id)[1]["data"]
    results = run_concurrent([reader.clone_session(), reader.clone_session()], "POST", "/api/borrows",
                             body={"bookId": concurrent_book_id})
    successes = [x for x in results if ok(x)]
    failures = [x for x in results if x[0] == 400]
    check("并发重复借阅仅一次成功", len(successes) == 1 and len(failures) == 1, [(x[0], msg(x)) for x in results])
    time.sleep(0.2)
    book1_after = reader.call("GET", "/api/books/%d" % concurrent_book_id)[1]["data"]
    check("并发借阅后库存只扣减 1 册", book1_after["availableStock"] == book1_before["availableStock"] - 1,
          (book1_before["availableStock"], book1_after["availableStock"]))
    if successes:
        rec = successes[0][1]["data"]
        rr = reader.call("POST", "/api/borrows/%d/return" % rec["id"])
        restocked = reader.call("GET", "/api/books/%d" % concurrent_book_id)[1]["data"]["availableStock"]
        check("并发借阅成功记录可正常归还并恢复库存", ok(rr) and restocked == book1_before["availableStock"], rr)

# ============ 六、管理员：分类 / 图书 / 上传 / 用户 / 日志 / 看板 ============
print("\n[六] 管理员业务功能")

# 6.1 分类 CRUD
ts = str(int(time.time()))[-8:]
code = "T" + ts
r = admin.call("POST", "/api/categories", body={"name": "测试分类" + ts, "code": code, "description": "自动化测试分类", "sortOrder": 99})
check("新增分类", ok(r), r)
cat_id = r[1]["data"]["id"] if ok(r) else None
if cat_id:
    r = admin.call("PUT", "/api/categories/%d" % cat_id, body={"name": "测试分类" + ts + "改", "code": code, "description": "已修改", "sortOrder": 98})
    check("修改分类", ok(r) and r[1]["data"]["name"].endswith("改"), r)
    r = admin.call("DELETE", "/api/categories/%d" % cat_id)
    check("删除空分类", ok(r), r)
r = admin.call("DELETE", "/api/categories/1")
check("分类下存在图书时禁止删除", r[0] == 400, r)
r = admin.call("POST", "/api/categories", body={"name": "文学", "code": "LIT2"})
check("分类名称重复校验", r[0] == 400, r)

# 6.2 图书 CRUD + 图片上传
isbn = "978" + str(int(time.time() * 10))[-10:]
r = admin.call("POST", "/api/books", body={
    "title": "自动化测试图书" + ts, "author": "测试作者", "isbn": isbn, "categoryId": 2,
    "publisher": "测试出版社", "publishDate": "2024-01-01", "price": 66.60,
    "totalStock": 2, "status": "ON_SHELF", "description": "由 e2e 测试脚本创建的图书"
})
check("新增图书", ok(r), r)
book_id = r[1]["data"]["id"] if ok(r) else None
if book_id:
    check("新增图书默认可借库存 = 总库存", r[1]["data"]["availableStock"] == 2, r[1]["data"])
    r = admin.call("POST", "/api/books", body={"title": "重复ISBN", "author": "某人", "isbn": isbn, "categoryId": 2, "totalStock": 1})
    check("ISBN 重复校验", r[0] == 400 and "ISBN" in msg(r), r)

    # 上传合法 PNG
    r = admin.call("POST", "/api/books", body={"title": "", "author": "x", "isbn": "9781234567890", "categoryId": 2, "totalStock": 1})
    check("图书必填字段校验（书名为空）", r[0] == 400, r)

    up = admin.upload("/api/upload/image", "cover.png", PNG_BYTES, "image/png")
    check("上传 PNG 封面成功", ok(up) and up[1]["data"]["url"].startswith("/uploads/"), up)
    cover_url = up[1]["data"]["url"] if ok(up) else None
    if cover_url:
        req = urllib.request.Request(BASE + cover_url)
        with urllib.request.urlopen(req, timeout=15) as resp:
            body = resp.read()
            check("上传后的封面可通过 URL 访问", resp.status == 200 and body == PNG_BYTES and
                  "image/png" in resp.headers.get("Content-Type", ""), resp.headers.get("Content-Type"))

    bad = admin.upload("/api/upload/image", "evil.txt", b"hello world", "text/plain")
    check("上传非图片扩展名被拒绝", bad[0] == 400, bad)
    fake = admin.upload("/api/upload/image", "fake.png", b"this is not a png file", "image/png")
    check("伪造扩展名的非图片文件被拒绝", fake[0] == 400 and "不匹配" in msg(fake), fake)

    upd = {
        "title": "自动化测试图书" + ts + "（修订）", "author": "测试作者", "isbn": isbn, "categoryId": 2,
        "publisher": "测试出版社", "publishDate": "2024-01-01", "price": 88.00,
        "totalStock": 3, "status": "ON_SHELF", "description": "已修改", "coverUrl": cover_url
    }
    r = admin.call("PUT", "/api/books/%d" % book_id, body=upd)
    check("修改图书（含封面 URL）", ok(r) and r[1]["data"]["title"].endswith("（修订）") and
          r[1]["data"]["availableStock"] == 3 and r[1]["data"]["coverUrl"] == cover_url, r)
    r = admin.call("GET", "/api/books", params={"keyword": "自动化测试图书" + ts})
    check("新增图书可被检索并命中缓存", ok(r) and r[1]["data"]["total"] == 1 and r[1]["data"]["list"][0]["id"] == book_id, r)
    r = admin.call("DELETE", "/api/books/%d" % book_id)
    check("删除无借阅记录的图书", ok(r), r)
    r = admin.call("GET", "/api/books/%d" % book_id)
    check("删除后查询详情返回 404", r[0] == 404, r)
borrowed_sample = admin.call("GET", "/api/borrows", params={"status": "BORROWED", "size": 1})[1]["data"]["list"]
if borrowed_sample:
    borrowed_book_id = borrowed_sample[0]["bookId"]
    r = admin.call("DELETE", "/api/books/%d" % borrowed_book_id)
    check("存在借阅记录的图书禁止删除", r[0] == 400 and "借阅记录" in msg(r), r)

    # 库存下限校验：把存在在借记录的图书总库存改为 0 应失败
    book_detail = admin.call("GET", "/api/books/%d" % borrowed_book_id)[1]["data"]
    r = admin.call("PUT", "/api/books/%d" % borrowed_book_id, body={
        "title": book_detail["title"], "author": book_detail["author"], "isbn": book_detail["isbn"],
        "categoryId": book_detail["categoryId"], "totalStock": 0,
        "status": book_detail["status"], "price": book_detail["price"]
    })
    check("总库存小于在借数量时被拒绝", r[0] == 400 and "总库存" in msg(r), r)
else:
    check("库存下限校验准备：存在在借记录", False)

# 6.3 用户管理
uname = "e2euser" + ts
r = admin.call("POST", "/api/users", body={"username": uname, "password": "test123456", "realName": "测试用户" + ts,
                                          "phone": "13812345678", "email": "e2e@test.com", "role": "READER", "status": 1})
check("管理员新增用户", ok(r), r)
uid = r[1]["data"]["id"] if ok(r) else None
if uid:
    r = admin.call("PUT", "/api/users/%d" % uid, body={"realName": "测试用户改", "phone": "13987654321", "email": "e2e2@test.com", "role": "READER", "status": 1})
    check("管理员修改用户资料", ok(r) and r[1]["data"]["realName"] == "测试用户改", r)
    r = admin.call("PUT", "/api/users/%d/password" % uid, body={"password": "newpass123"})
    check("管理员重置用户密码", ok(r), r)
    r = admin.call("PUT", "/api/users/%d" % uid, body={"realName": "测试用户改", "role": "READER", "status": 0})
    check("管理员禁用用户", ok(r) and r[1]["data"]["status"] == 0, r)
    r = guest.call("POST", "/api/auth/login", body={"username": uname, "password": "newpass123"})
    check("被禁用用户使用新密码仍无法登录", r[0] == 400 and "禁用" in msg(r), r)
    r = admin.call("PUT", "/api/users/%d" % uid, body={"realName": "测试用户改", "role": "READER", "status": 1})
    check("管理员重新启用用户", ok(r) and r[1]["data"]["status"] == 1, r)
    r = guest.call("POST", "/api/auth/login", body={"username": uname, "password": "newpass123"})
    check("启用后使用重置后的新密码可登录", ok(r), r)
    guest.call("POST", "/api/auth/logout", body={})
    r = admin.call("DELETE", "/api/users/%d" % uid)
    check("删除无借阅记录的用户", ok(r), r)
# 6.3b 会话权限实时生效：角色调整 / 禁用立即影响已有会话
sess_name = "session" + ts
r = admin.call("POST", "/api/users", body={"username": sess_name, "password": "sess123456", "realName": "会话测试" + ts, "role": "ADMIN", "status": 1})
check("创建会话权限测试账号（管理员角色）", ok(r), r)
sess_id = r[1]["data"]["id"] if ok(r) else None
if sess_id:
    sc = Client()
    r = sc.call("POST", "/api/auth/login", body={"username": sess_name, "password": "sess123456"})
    check("会话权限测试账号登录成功", ok(r), r)
    r = sc.call("GET", "/api/users", params={"size": 1})
    check("管理员会话可访问用户管理接口", ok(r), r)
    r = admin.call("PUT", "/api/users/%d" % sess_id, body={"realName": "会话测试" + ts, "role": "READER", "status": 1})
    check("管理员将该账号降级为读者", ok(r) and r[1]["data"]["role"] == "READER", r)
    r = sc.call("GET", "/api/users", params={"size": 1})
    check("角色降级后旧会话立即失去管理员权限（403）", r[0] == 403, r)
    r = admin.call("PUT", "/api/users/%d" % sess_id, body={"realName": "会话测试" + ts, "role": "READER", "status": 0})
    check("管理员禁用该账号", ok(r), r)
    r = sc.call("GET", "/api/books")
    check("账号被禁用后旧会话立即失效（401）", r[0] == 401 and "禁用" in msg(r), r)
    admin.call("PUT", "/api/users/%d" % sess_id, body={"realName": "会话测试" + ts, "role": "READER", "status": 1})
    r = sc.call("GET", "/api/books")
    check("禁用时已被注销的旧会话不能自动恢复", r[0] == 401, r)
    r = sc.call("POST", "/api/auth/login", body={"username": sess_name, "password": "sess123456"})
    check("重新启用后重新登录可正常使用", ok(r), r)
    sc.call("POST", "/api/auth/logout", body={})
    r = admin.call("DELETE", "/api/users/%d" % sess_id)
    check("删除会话权限测试账号", ok(r), r)
else:
    check("会话权限测试账号创建失败", False, r)

borrowed_user_sample = admin.call("GET", "/api/borrows", params={"status": "BORROWED", "size": 1})[1]["data"]["list"]
if borrowed_user_sample:
    r = admin.call("DELETE", "/api/users/%d" % borrowed_user_sample[0]["userId"])
    check("存在借阅记录的用户禁止删除", r[0] == 400 and "借阅记录" in msg(r), r)
else:
    check("用户删除保护准备：存在在借记录", False)
admin_id = admin.call("GET", "/api/auth/me")[1]["data"]["id"]
r = admin.call("DELETE", "/api/users/%d" % admin_id)
check("不能删除当前登录账号", r[0] == 400, r)

# 6.4 管理员借阅列表与代还
r = admin.call("GET", "/api/borrows", params={"status": "RETURNED", "page": 1, "size": 5})
check("管理员分页查询借阅记录（按状态筛选）", ok(r) and all(x["status"] == "RETURNED" for x in r[1]["data"]["list"]), r)
r = admin.call("GET", "/api/borrows", params={"keyword": "林小阅", "size": 20})
check("按读者姓名检索借阅记录", ok(r) and r[1]["data"]["total"] >= 1 and
      all(x["username"] == "reader" for x in r[1]["data"]["list"]), r[1]["data"]["total"] if ok(r) else r)

# 6.5 数据看板
r = admin.call("GET", "/api/dashboard/stats")
if ok(r):
    d = r[1]["data"]
    ov = d.get("overview", {})
    check("看板 overview 字段完整", all(k in ov for k in ["bookTitles", "totalStock", "availableStock", "userCount", "activeBorrows", "overdueCount", "todayBorrows"]), ov)
    check("看板分类分布统计完整（6 个分类）", len(d.get("categoryStats", [])) == 6, d.get("categoryStats"))
    check("看板近 6 个月趋势完整", len(d.get("monthlyTrend", [])) == 6, d.get("monthlyTrend"))
    check("看板热门图书 TOP5 且按借阅次数降序", len(d.get("hotBooks", [])) == 5 and
          [b["borrowCount"] for b in d["hotBooks"]] == sorted([b["borrowCount"] for b in d["hotBooks"]], reverse=True), d.get("hotBooks"))
    check("看板包含我的借阅统计", "my" in d and "active" in d["my"], d.get("my"))
else:
    check("获取数据看板", False, r)

# 6.6 操作日志（AOP，异步写入，稍等落库）
time.sleep(0.8)
r = admin.call("GET", "/api/logs", params={"page": 1, "size": 100})
check("管理员分页查询操作日志", ok(r) and r[1]["data"]["total"] >= 10, r[1]["data"]["total"] if ok(r) else r)
if ok(r):
    logs = r[1]["data"]["list"]
    rebuilt = [x for x in logs if x["module"] == "图书管理" and x["action"] == "新增图书"]
    check("AOP 记录了“新增图书”操作日志", len(rebuilt) >= 1, logs[:1])
    check("AOP 日志包含耗时、IP、请求地址", all(x.get("durationMs") is not None and x.get("ip") and x.get("requestUri") for x in logs))
    login_logs = [x for x in logs if x["action"] == "用户登录"]
    check("登录日志中密码字段已脱敏", len(login_logs) >= 1 and all("******" in (x["params"] or "") for x in login_logs) and
          all("admin123" not in (x["params"] or "") and "123456" not in (x["params"] or "") for x in login_logs), login_logs[:1])
r = admin.call("GET", "/api/logs", params={"keyword": "新增用户", "page": 1, "size": 50})
check("新增用户日志中手机号与邮箱已脱敏", ok(r) and r[1]["data"]["total"] >= 1 and
      all("******" in (x["params"] or "") and "13812345678" not in (x["params"] or "") and "e2e@test.com" not in (x["params"] or "")
          for x in r[1]["data"]["list"]), [(x["action"], x["params"]) for x in r[1]["data"]["list"][:1]] if ok(r) else r)
r = admin.call("GET", "/api/logs", params={"success": 0, "page": 1, "size": 50})
check("可筛选失败操作日志（权限/校验失败也记录）", ok(r) and r[1]["data"]["total"] >= 1, r[1]["data"]["total"] if ok(r) else r)
today = date.today().isoformat()
r = admin.call("GET", "/api/logs", params={"dateFrom": today, "dateTo": today, "page": 1, "size": 5})
check("按日期范围筛选今日日志", ok(r) and r[1]["data"]["total"] >= 1, r[1]["data"]["total"] if ok(r) else r)
r = admin.call("GET", "/api/books", params={"page": 1, "size": 2})

# ============ 七、注册 / 个人中心 / 修改密码 / 退出 ============
print("\n[七] 注册、个人中心与退出")
new_name = "selfreg" + ts
reg = register_with_captcha(anon, {"username": new_name, "password": "abc123456", "confirmPassword": "abc123456",
                                   "realName": "自助注册" + ts, "phone": "13700001111", "email": "self@test.com"})
check("新用户注册成功", ok(reg) and reg[1]["data"]["role"] == "READER", reg)
r = anon.call("POST", "/api/auth/register", body={"username": new_name, "password": "abc123456", "confirmPassword": "abc123456", "realName": "重复"})
check("缺少/错误验证码注册被拒绝", r[0] == 400 and ("验证码" in msg(r)), r)
r = register_with_captcha(anon, {"username": new_name, "password": "abc123456", "confirmPassword": "abc123456", "realName": "重复"})
check("重复用户名注册被拒绝", r[0] == 400 and "已被注册" in msg(r), r)
r = register_with_captcha(anon, {"username": "bad" + ts, "password": "abc123456", "confirmPassword": "abc999999", "realName": "密码不一致"})
check("两次密码不一致校验", r[0] == 400 and "不一致" in msg(r), r)
self_client = Client()
r = self_client.call("POST", "/api/auth/login", body={"username": new_name, "password": "abc123456"})
check("新注册用户登录成功", ok(r), r)
r = self_client.call("PUT", "/api/auth/profile", body={"realName": "自助注册改" + ts, "phone": "13600002222", "email": "self2@test.com"})
check("修改个人资料", ok(r) and r[1]["data"]["realName"].startswith("自助注册改"), r)
r = self_client.call("PUT", "/api/auth/password", body={"oldPassword": "wrongold", "newPassword": "xyz987654", "confirmPassword": "xyz987654"})
check("原密码错误时修改密码被拒绝", r[0] == 400 and "原密码" in msg(r), r)
r = self_client.call("PUT", "/api/auth/password", body={"oldPassword": "abc123456", "newPassword": "xyz987654", "confirmPassword": "xyz987654"})
check("修改密码成功", ok(r), r)
self_client.call("POST", "/api/auth/logout", body={})
r = self_client.call("GET", "/api/auth/me")
check("退出后访问受保护接口返回 401", r[0] == 401, r)
r = self_client.call("POST", "/api/auth/login", body={"username": new_name, "password": "abc123456"})
check("旧密码登录失败", r[0] == 400, r)
r = self_client.call("POST", "/api/auth/login", body={"username": new_name, "password": "xyz987654"})
check("新密码登录成功", ok(r), r)
# 管理员清理该测试用户
r = admin.call("GET", "/api/users", params={"keyword": new_name})
if ok(r) and r[1]["data"]["list"]:
    admin.call("DELETE", "/api/users/%d" % r[1]["data"]["list"][0]["id"])

# 7.1 登录失败限流（用户名 + IP 维度）
lock_name = "lock" + ts
register_with_captcha(anon, {"username": lock_name, "password": "abc123456", "confirmPassword": "abc123456", "realName": "限流测试"})
lc = Client()
wrong_results = [lc.call("POST", "/api/auth/login", body={"username": lock_name, "password": "wrongpwd"}) for _ in range(5)]
check("连续 5 次密码错误均提示用户名或密码错误", all(x[0] == 400 and "用户名或密码错误" in msg(x) for x in wrong_results),
      [(x[0], msg(x)) for x in wrong_results[:2]])
r = lc.call("POST", "/api/auth/login", body={"username": lock_name, "password": "abc123456"})
check("连续失败达到 5 次后即使密码正确也被暂时锁定", r[0] == 400 and "登录失败次数过多" in msg(r), r)
r = admin.call("GET", "/api/users", params={"keyword": lock_name})
if ok(r) and r[1]["data"]["list"]:
    admin.call("DELETE", "/api/users/%d" % r[1]["data"]["list"][0]["id"])
other = Client()
r = other.call("POST", "/api/auth/login", body={"username": "admin", "password": "admin123"})
check("限流按用户名隔离，其他账号登录不受影响", ok(r), r)
other.call("POST", "/api/auth/logout", body={})

# ============ 九、亮点扩展：罚金在线缴纳 / AI 图书助手 / 运行监控 ============
print("\n[九] 亮点扩展（罚金在线缴纳 / AI 图书助手 / 运行监控）")
# 9.1 罚金缴纳：读者本人已归还且产生罚金的记录（种子数据含逾期归还记录）
r = reader.call("GET", "/api/borrows/my", params={"size": 100})
my_records = r[1]["data"]["list"] if ok(r) else []
fine_rec = next((x for x in my_records if float(x.get("fine") or 0) > 0 and x.get("status") == "RETURNED"), None)
check("我的借阅中存在已归还且有罚金的记录", fine_rec is not None, my_records[:1])
paid_via_mock = False
if fine_rec:
    r = reader.call("POST", "/api/fines/%d/pay" % fine_rec["id"])
    ok_order = ok(r) and abs(float(r[1]["data"]["amount"]) - float(fine_rec["fine"])) < 0.001
    channel = r[1]["data"]["channel"] if ok_order else ""
    check("创建罚金缴费单成功（支付宝沙箱或本地模拟收银台自动选择）",
          ok_order and channel in ("MOCK", "ALIPAY_SANDBOX"), r)
    out_no = r[1]["data"]["outTradeNo"] if ok_order else None
    if out_no:
        r2 = reader.call("POST", "/api/fines/%d/pay" % fine_rec["id"])
        check("重复创建缴费单复用同一待支付订单（幂等）", ok(r2) and r2[1]["data"]["outTradeNo"] == out_no, r2)
        if channel == "MOCK":
            check("未配置支付宝沙箱时返回本地模拟收银台标记", r[1]["data"]["mock"] is True, r[1]["data"])
            r = reader.call("POST", "/api/fines/mock-confirm", body={"outTradeNo": out_no})
            paid_via_mock = ok(r)
            check("模拟收银台确认支付成功并写入交易号",
                  ok(r) and r[1]["data"]["status"] == "PAID" and (r[1]["data"]["tradeNo"] or "").startswith("MOCK")
                  and r[1]["data"]["paidAt"], r)
            r = reader.call("GET", "/api/fines/my")
            check("我的缴费记录可查出已支付订单",
                  ok(r) and any(p["outTradeNo"] == out_no and p["status"] == "PAID" for p in r[1]["data"]), r[1]["data"] if ok(r) else r)
            r = reader.call("POST", "/api/fines/%d/pay" % fine_rec["id"])
            check("已结清的罚金不可重复缴纳", r[0] == 400 and "已结清" in msg(r), r)
        else:
            check("配置支付宝沙箱后返回带 RSA2 签名的收银台地址",
                  r[1]["data"]["mock"] is False and str(r[1]["data"].get("payUrl", "")).startswith(
                      "https://openapi-sandbox.dl.alipaydev.com/gateway.do?") and "sign=" in r[1]["data"]["payUrl"],
                  str(r[1]["data"].get("payUrl", ""))[:90])
            r = reader.call("GET", "/api/fines/my")
            check("我的缴费记录可查出待支付订单",
                  ok(r) and any(p["outTradeNo"] == out_no and p["status"] == "UNPAID" for p in r[1]["data"]), r[1]["data"] if ok(r) else r)
            # 未付款时访问沙箱同步回跳地址：应 302 回 paid=0 且订单仍为待支付（不误判成功）
            req = urllib.request.Request(BASE + "/api/fines/alipay/return?out_trade_no=" + out_no)
            resp = urllib.request.urlopen(req, timeout=20)
            check("未支付时回跳确认不会误置已支付", resp.geturl().find("paid=0") >= 0, resp.geturl())
# 动态选取他人的已归还罚金记录，验证管理员也不能代缴
other_fine_rows = admin.call("GET", "/api/borrows", params={"status": "RETURNED", "size": 100})[1]["data"]["list"]
other_fine = next((x for x in other_fine_rows
                   if x["username"] != "reader" and float(x.get("fine") or 0) > 0), None)
check("缴费越权测试准备：存在他人罚金记录", other_fine is not None)
if other_fine:
    r = admin.call("POST", "/api/fines/%d/pay" % other_fine["id"])
    check("只能为本人借阅记录缴纳罚金（管理员代缴他人记录被拒）", r[0] == 403, r)
# 9.2 AI 图书助手：仅校验参数（不在自动化脚本中调用真实大模型，避免网络与费用波动）
r = reader.call("POST", "/api/ai/chat", body={"message": "  "})
check("AI 助手空消息校验返回 400", r[0] == 400 and "请输入" in msg(r), r)
r = reader.call("POST", "/api/ai/chat", body={"message": "x" * 301})
check("AI 助手问题过长校验返回 400", r[0] == 400 and "300" in msg(r), r)
# 9.3 运行监控：仅管理员可用
r = reader.call("GET", "/api/monitor/overview")
check("读者访问运行监控返回 403", r[0] == 403, r)
r = admin.call("GET", "/api/monitor/overview")
if ok(r):
    d = r[1]["data"]
    check("运行监控返回完整指标（调用量/成功率/耗时/逐小时/模块/慢操作/罚金）",
          all(k in d for k in ["calls", "successRate", "avgMs", "maxMs", "hourly", "modules", "slowActions", "finance"])
          and len(d.get("hourly", [])) == 24 and d["calls"] >= 10,
          {k: d.get(k) for k in ["calls", "successRate", "avgMs", "finance"]})
    fin = d.get("finance", {})
    if paid_via_mock:
        check("运行监控统计到已收罚金（笔数与金额）",
              fin.get("paidCount", 0) >= 1 and float(fin.get("paidAmount", 0)) >= 1.0, fin)
    else:
        check("运行监控返回罚金汇总字段（支付宝沙箱模式下无已结清订单时为 0）",
              "paidCount" in fin and "paidAmount" in fin and float(fin.get("paidAmount", -1)) >= 0, fin)
else:
    check("获取运行监控数据", False, r)

# ============ 八、退出登录 / 会话失效 ============
print("\n[八] 会话与退出")
admin.call("POST", "/api/auth/logout", body={})
r = admin.call("GET", "/api/books")
check("管理员退出后会话失效（401）", r[0] == 401, r)
reader.call("POST", "/api/auth/logout", body={})

print("\n" + "=" * 60)
print("测试完成：通过 %d 项，失败 %d 项" % (PASS, FAIL))
if FAILURES:
    print("失败用例：")
    for f in FAILURES:
        print("  - " + f)
print("=" * 60)
sys.exit(1 if FAIL else 0)
