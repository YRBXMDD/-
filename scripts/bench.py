# -*- coding: utf-8 -*-
"""
知阅图书借阅管理系统 - 轻量接口性能基准（Python 标准库，无第三方依赖）
对比场景：
  A. 热点查询（命中 Redis 缓存）：固定参数重复请求
  B. 冷查询（穿透缓存 → 回源数据库并回填缓存）：每次唯一关键词
  C. 混合查询（50% 命中 / 50% 回源）
用法：python scripts/bench.py [baseUrl] [requests] [concurrency]
说明：仅用于课程演示与趋势对比，非严谨压测工具；请求量小，不依赖外部压测平台。
"""
import json
import random
import statistics
import sys
import threading
import time
import urllib.parse
import urllib.request
import http.cookiejar
from concurrent.futures import ThreadPoolExecutor

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080"
TOTAL = int(sys.argv[2]) if len(sys.argv) > 2 else 120
CONCURRENCY = int(sys.argv[3]) if len(sys.argv) > 3 else 12


def login():
    jar = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    req = urllib.request.Request(
        BASE + "/api/auth/login",
        data=json.dumps({"username": "admin", "password": "admin123"}).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with opener.open(req, timeout=10) as resp:
        assert resp.status == 200
    return opener


def one_request(opener, path):
    start = time.perf_counter()
    try:
        with opener.open(BASE + path, timeout=15) as resp:
            resp.read()
            ok = resp.status == 200
    except Exception:
        ok = False
    cost_ms = (time.perf_counter() - start) * 1000.0
    return ok, cost_ms


def percentile(values, p):
    if not values:
        return 0.0
    ordered = sorted(values)
    k = max(0, min(len(ordered) - 1, int(round((p / 100.0) * (len(ordered) - 1)))))
    return ordered[k]


def run_scenario(name, opener, path_factory):
    # 预热连接与序列化等一次性开销
    for i in range(4):
        one_request(opener, path_factory(i))
    paths = [path_factory(i) for i in range(TOTAL)]
    results = []
    lock = threading.Lock()

    def worker(path):
        ok, ms = one_request(opener, path)
        with lock:
            results.append((ok, ms))

    wall_start = time.perf_counter()
    with ThreadPoolExecutor(max_workers=CONCURRENCY) as pool:
        list(pool.map(worker, paths))
    wall = time.perf_counter() - wall_start

    ok_count = sum(1 for ok, _ in results if ok)
    latencies = [ms for ok, ms in results if ok]
    avg = statistics.mean(latencies) if latencies else 0.0
    p95 = percentile(latencies, 95)
    qps = ok_count / wall if wall > 0 else 0.0
    print("| %s | %d | %d | %.1f | %.1f | %.1f | %.0f |" % (
        name, len(paths), CONCURRENCY, avg, p95, max(latencies or [0.0]), qps))
    return {"name": name, "requests": len(paths), "concurrency": CONCURRENCY,
            "ok": ok_count, "avg": avg, "p95": p95, "max": max(latencies or [0.0]), "qps": qps}


def main():
    opener = login()
    # 清理测试关键词缓存，避免污染既有演示缓存（正常业务中由 TTL 过期）
    print("=" * 78)
    print("知阅图书借阅管理系统 · 轻量性能基准  服务：%s  每场景 %d 请求 / 并发 %d" % (BASE, TOTAL, CONCURRENCY))
    print("=" * 78)
    print("| 场景 | 请求数 | 并发 | 平均耗时(ms) | P95(ms) | 最大(ms) | QPS |")
    print("|---|---|---|---|---|---|---|")
    stamp = int(time.time())

    hot = run_scenario("热点查询（命中 Redis 缓存）", opener,
                       lambda i: "/api/books?page=1&size=8")
    cold = run_scenario("冷查询（回源数据库并回填缓存）", opener,
                        lambda i: "/api/books?page=1&size=8&keyword=bench" + str(stamp) + "_" + str(i))
    mixed = run_scenario("混合查询（50% 命中 / 50% 回源）", opener,
                         lambda i: "/api/books?page=1&size=8" if i % 2 == 0
                         else "/api/books?page=1&size=8&keyword=bench" + str(stamp) + "_m" + str(i))
    print("=" * 78)
    speedup = (cold["avg"] / hot["avg"]) if hot["avg"] > 0 else 0
    print("缓存加速比（冷查询平均耗时 / 热点查询平均耗时）：%.2fx" % speedup)
    print("说明：数据量为 36 本图书 + 本机 MySQL/Redis/Tomcat，结果受机器负载影响存在波动，仅作趋势参考。")
    # 退出码固定 0，便于 CI/脚本调用；失败请求数通过输出体现
    return 0 if all(s["ok"] == s["requests"] for s in (hot, cold, mixed)) else 1


if __name__ == "__main__":
    sys.exit(main())
