package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.entity.FinePayment;
import com.zhiyue.library.service.FinePaymentService;
import com.zhiyue.library.util.WebUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 逾期罚金缴纳接口：创建缴费单（支付宝沙箱 / 本地模拟收银台）、模拟支付确认、我的缴费记录、
 * 支付宝同步回跳与异步通知。回跳/通知不经过登录拦截，以"主动查单 + 金额校验"确认支付结果。
 */
@RestController
@RequestMapping("/api/fines")
public class FineController {

    private static final Logger log = LoggerFactory.getLogger(FineController.class);
    /** 公开支付回调按 IP 限流：每分钟最多 20 次，防止匿名请求滥用外部查单 */
    private static final int CALLBACK_MAX_PER_MINUTE = 20;
    private static final ConcurrentHashMap<String, Deque<Long>> CALLBACK_WINDOWS = new ConcurrentHashMap<>();

    private final FinePaymentService finePaymentService;

    /** 对外固定基址（如 https://library.example.com），配置后不采信 Host 头 */
    @Value("${app.public-base-url:}")
    private String publicBaseUrl;
    /** 允许从 Host 头推导基址的主机名白名单，默认仅本机 */
    @Value("${app.allowed-hosts:127.0.0.1,localhost}")
    private String allowedHosts;

    public FineController(FinePaymentService finePaymentService) {
        this.finePaymentService = finePaymentService;
    }

    @PostMapping("/{recordId}/pay")
    @LogOperation(module = "罚金缴纳", action = "创建缴费单")
    public Result<Map<String, Object>> pay(@PathVariable Long recordId, HttpServletRequest request) {
        return Result.ok("缴费单已创建", finePaymentService.create(recordId, baseUrl(request)));
    }

    @PostMapping("/mock-confirm")
    @LogOperation(module = "罚金缴纳", action = "模拟收银台支付")
    public Result<FinePayment> mockConfirm(@RequestBody Map<String, String> body) {
        String outTradeNo = body == null ? null : body.get("outTradeNo");
        return Result.ok("支付成功，罚金已结清", finePaymentService.mockConfirm(outTradeNo));
    }

    @GetMapping("/my")
    @LogOperation(module = "罚金缴纳", action = "查询我的缴费记录")
    public Result<List<FinePayment>> my() {
        return Result.ok(finePaymentService.listMy());
    }

    /** 支付宝同步回跳：确认支付后重定向回前端"我的借阅"页 */
    @GetMapping("/alipay/return")
    public void alipayReturn(HttpServletRequest request, HttpServletResponse response) throws IOException {
        checkCallbackRateLimit(request);
        Map<String, String> params = flatten(request);
        boolean paid = false;
        try {
            finePaymentService.confirmAlipayReturn(params);
            paid = true;
        } catch (Exception e) {
            log.warn("支付宝回跳确认失败：{}", e.getMessage());
        }
        String target;
        try {
            target = baseUrl(request) + "/#/my-borrows?paid=" + (paid ? 1 : 0);
        } catch (BusinessException e) {
            // Host 不可信时不做跨站重定向，仅回退到相对路径
            String contextPath = request.getContextPath() == null ? "" : request.getContextPath();
            target = contextPath + "/#/my-borrows?paid=0";
        }
        response.sendRedirect(target);
    }

    /** 支付宝异步通知（可选，需要公网可达的 notify_url） */
    @PostMapping("/alipay/notify")
    public String alipayNotify(HttpServletRequest request) {
        checkCallbackRateLimit(request);
        try {
            finePaymentService.handleAlipayNotify(flatten(request));
            return "success";
        } catch (Exception e) {
            log.warn("支付宝异步通知处理失败：{}", e.getMessage());
            return "failure";
        }
    }

    private void checkCallbackRateLimit(HttpServletRequest request) {
        String key = WebUtils.clientIp(request);
        long now = System.currentTimeMillis();
        Deque<Long> window = CALLBACK_WINDOWS.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() > 60_000L) {
                window.pollFirst();
            }
            if (window.size() >= CALLBACK_MAX_PER_MINUTE) {
                throw new BusinessException(429, "回调请求过于频繁，请稍后再试");
            }
            window.addLast(now);
        }
        if (CALLBACK_WINDOWS.size() > 1000) {
            CALLBACK_WINDOWS.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty() || now - e.getValue().peekLast() > 60_000L;
                }
            });
        }
    }

    private Map<String, String> flatten(HttpServletRequest request) {
        Map<String, String> params = new HashMap<>();
        request.getParameterMap().forEach((k, v) -> params.put(k, v.length > 0 ? v[0] : ""));
        return params;
    }

    private String baseUrl(HttpServletRequest request) {
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            String configured = publicBaseUrl.trim();
            return configured.endsWith("/") ? configured.substring(0, configured.length() - 1) : configured;
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        Set<String> trusted = new HashSet<>();
        for (String item : allowedHosts.split(",")) {
            String h = item.trim().toLowerCase(Locale.ROOT);
            if (!h.isEmpty()) {
                trusted.add(h);
            }
        }
        if (!trusted.contains(host == null ? "" : host.toLowerCase(Locale.ROOT))) {
            throw new BusinessException(403, "Host 不被信任，请配置 app.public-base-url 或 app.allowed-hosts");
        }
        int port = request.getServerPort();
        String contextPath = request.getContextPath() == null ? "" : request.getContextPath();
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port) + contextPath;
    }
}
