package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.entity.FinePayment;
import com.zhiyue.library.service.FinePaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 逾期罚金缴纳接口：创建缴费单（支付宝沙箱 / 本地模拟收银台）、模拟支付确认、我的缴费记录、
 * 支付宝同步回跳与异步通知。回跳/通知不经过登录拦截，以"主动查单 + 金额校验"确认支付结果。
 */
@RestController
@RequestMapping("/api/fines")
public class FineController {

    private static final Logger log = LoggerFactory.getLogger(FineController.class);

    private final FinePaymentService finePaymentService;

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
        Map<String, String> params = flatten(request);
        try {
            finePaymentService.confirmAlipayReturn(params);
            response.sendRedirect(baseUrl(request) + "/#/my-borrows?paid=1");
        } catch (Exception e) {
            log.warn("支付宝回跳确认失败：{}", e.getMessage());
            response.sendRedirect(baseUrl(request) + "/#/my-borrows?paid=0");
        }
    }

    /** 支付宝异步通知（可选，需要公网可达的 notify_url） */
    @PostMapping("/alipay/notify")
    public String alipayNotify(HttpServletRequest request) {
        try {
            finePaymentService.handleAlipayNotify(flatten(request));
            return "success";
        } catch (Exception e) {
            log.warn("支付宝异步通知处理失败：{}", e.getMessage());
            return "failure";
        }
    }

    private Map<String, String> flatten(HttpServletRequest request) {
        Map<String, String> params = new HashMap<>();
        request.getParameterMap().forEach((k, v) -> params.put(k, v.length > 0 ? v[0] : ""));
        return params;
    }

    private String baseUrl(HttpServletRequest request) {
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        String contextPath = request.getContextPath() == null ? "" : request.getContextPath();
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port) + contextPath;
    }
}
