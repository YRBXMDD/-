package com.zhiyue.library.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 支付宝沙箱客户端（RSA2 加签 / 验签 / 电脑网站支付 / 交易查询）。
 * 配置位于 secret.properties（不入 git）：alipay.app-id / private-key / alipay-public-key / gateway。
 * 未配置 app-id 或应用私钥时 isConfigured() 为 false，业务自动降级为本地模拟收银台。
 * 说明：仅使用 JDK 自带安全组件与 HttpClient，不引入支付宝 SDK，便于在 SSM 课程项目中展示签名流程。
 */
@Component
public class AlipaySandboxClient {

    private static final Logger log = LoggerFactory.getLogger(AlipaySandboxClient.class);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String PAGE_PAY_PRODUCT_CODE = "FAST_INSTANT_TRADE_PAY";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${alipay.app-id:}")
    private String appId;
    @Value("${alipay.private-key:}")
    private String privateKeyBase64;
    @Value("${alipay.alipay-public-key:}")
    private String alipayPublicKeyBase64;
    @Value("${alipay.gateway:https://openapi-sandbox.dl.alipaydev.com/gateway.do}")
    private String gateway;
    @Value("${alipay.sign-type:RSA2}")
    private String signType;
    @Value("${alipay.notify-url:}")
    private String notifyUrl;

    public AlipaySandboxClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public boolean isConfigured() {
        // 支付宝公钥是验签的前提：缺少公钥时禁止走沙箱通道，自动降级为本地模拟收银台
        return notBlank(appId) && notBlank(privateKeyBase64) && canVerifySign();
    }

    /** 是否配置了支付宝公钥（用于验签；未配置时仅能依赖主动查单结果，仍会校验金额与订单状态） */
    public boolean canVerifySign() {
        return notBlank(alipayPublicKeyBase64);
    }

    /** 生成电脑网站支付（alipay.trade.page.pay）跳转地址（GET 表单，含 RSA2 签名） */
    public String buildPagePayUrl(String outTradeNo, BigDecimal amount, String subject, String returnUrl) {
        requireConfigured();
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("out_trade_no", outTradeNo);
        biz.put("product_code", PAGE_PAY_PRODUCT_CODE);
        biz.put("total_amount", amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
        biz.put("subject", subject);

        TreeMap<String, String> params = baseParams("alipay.trade.page.pay", biz);
        params.put("return_url", returnUrl);
        if (notBlank(notifyUrl)) {
            params.put("notify_url", notifyUrl);
        }
        String signContent = signContent(params);
        String sign = sign(signContent);
        return gateway + "?" + encodedParams(params) + "&sign=" + encode(sign);
    }

    /**
     * 主动查询交易（alipay.trade.query），用于同步回跳后的支付结果确认（无需公网回调地址）。
     * 返回 map：code / msg / tradeStatus / tradeNo / totalAmount / outTradeNo
     */
    public Map<String, Object> queryTrade(String outTradeNo) {
        requireConfigured();
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("out_trade_no", outTradeNo);
        TreeMap<String, String> params = baseParams("alipay.trade.query", biz);
        String sign = sign(signContent(params));
        Map<String, String> form = new LinkedHashMap<>(params);
        form.put("sign", sign);

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(gateway))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(encodedParams(form)))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return parseTradeResponse(response.body(), outTradeNo);
        } catch (IllegalStateException e) {
            log.warn("支付宝交易查询失败：{}", e.getMessage());
            throw new IllegalStateException("支付结果查询失败，请稍后重试");
        } catch (Exception e) {
            log.warn("支付宝交易查询异常：{}", e.getMessage());
            throw new IllegalStateException("支付结果查询失败，请稍后重试");
        }
    }

    /**
     * 解析并校验 alipay.trade.query 响应（包级可见，便于单元测试）。
     * 按支付宝开放平台规范：响应签名是对 xxx_response 节点的“原始 JSON 文本”做 SHA256WithRSA 验签，
     * 不能把字段重排成 k=v&amp; 形式（那是请求参数的加签方式）。
     */
    Map<String, Object> parseTradeResponse(String body, String requestedOutTradeNo) {
        if (!notBlank(body)) {
            throw new IllegalStateException("支付宝查询响应为空");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException("支付宝查询响应解析失败");
        }
        String nodeName;
        if (root != null && root.has("alipay_trade_query_response")) {
            nodeName = "alipay_trade_query_response";
        } else if (root != null && root.has("error_response")) {
            nodeName = "error_response";
        } else {
            throw new IllegalStateException("支付宝查询响应缺少业务节点");
        }
        JsonNode node = root.path(nodeName);
        String sign = root.path("sign").asText("");

        if ("error_response".equals(nodeName)) {
            // 错误响应仅用于透传错误码/原因，不允许据此确认支付；带签名时仍校验签名完整性
            if (notBlank(sign) && !verifyRawResponseSign(body, nodeName, sign)) {
                throw new IllegalStateException("支付宝查询错误响应验签失败");
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("code", node.path("code").asText(""));
            result.put("msg", responseMessage(node));
            result.put("tradeStatus", "");
            result.put("tradeNo", "");
            result.put("totalAmount", "");
            result.put("outTradeNo", "");
            return result;
        }

        if (!notBlank(sign)) {
            throw new IllegalStateException("支付宝查询响应缺少签名");
        }
        if (!verifyRawResponseSign(body, nodeName, sign)) {
            throw new IllegalStateException("支付宝查询响应验签失败");
        }
        // 按公开文档 trade.query 业务响应通常不回传 app_id：仅在响应携带时必须与配置一致
        String responseAppId = node.path("app_id").asText("");
        if (notBlank(responseAppId) && !responseAppId.equals(appId)) {
            throw new IllegalStateException("支付宝查询响应 app_id 不匹配");
        }
        String code = node.path("code").asText("");
        if ("10000".equals(code) && !String.valueOf(requestedOutTradeNo).equals(node.path("out_trade_no").asText(""))) {
            throw new IllegalStateException("支付宝查询响应订单号与请求不一致");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", code);
        result.put("msg", responseMessage(node));
        result.put("tradeStatus", node.path("trade_status").asText(""));
        result.put("tradeNo", node.path("trade_no").asText(""));
        result.put("totalAmount", node.path("total_amount").asText(""));
        result.put("outTradeNo", node.path("out_trade_no").asText(""));
        return result;
    }

    /** 优先取 sub_msg（具体业务原因），为空时回退 msg */
    private String responseMessage(JsonNode node) {
        String subMsg = node.path("sub_msg").asText("");
        return notBlank(subMsg) ? subMsg : node.path("msg").asText("");
    }

    /** 对响应业务节点的原始 JSON 文本做 RSA2 验签 */
    private boolean verifyRawResponseSign(String body, String nodeName, String sign) {
        String rawNode = extractResponseNode(body, nodeName);
        if (rawNode == null) {
            return false;
        }
        return verifySignature(rawNode, sign);
    }

    /**
     * 从网关响应原文中截取指定业务节点对应的 JSON 对象原文（保留原始空白与字段顺序，验签必须使用原文）。
     * 返回 null 表示未找到或括号不匹配。
     */
    static String extractResponseNode(String body, String nodeName) {
        if (body == null || nodeName == null) {
            return null;
        }
        String token = "\"" + nodeName + "\"";
        int key = body.indexOf(token);
        if (key < 0) {
            return null;
        }
        int colon = body.indexOf(':', key + token.length());
        if (colon < 0) {
            return null;
        }
        int start = -1;
        for (int i = colon + 1; i < body.length(); i++) {
            char c = body.charAt(i);
            if (!Character.isWhitespace(c)) {
                if (c == '{') {
                    start = i;
                }
                break;
            }
        }
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < body.length(); i++) {
            char c = body.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return body.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    /** 校验同步回跳 / 异步通知参数中的 RSA2 签名与关键业务字段 */
    public boolean verifyReturnParams(Map<String, String> params) {
        if (!canVerifySign() || params == null) {
            return false;
        }
        String sign = params.get("sign");
        if (!notBlank(sign)) {
            return false;
        }
        String signType = params.get("sign_type");
        if (signType != null && !signType.equalsIgnoreCase(this.signType)) {
            return false;
        }
        String appIdInParams = params.get("app_id");
        if (appIdInParams != null && !appIdInParams.equals(appId)) {
            return false;
        }
        TreeMap<String, String> data = new TreeMap<>();
        params.forEach((k, v) -> {
            if (v != null && !v.isEmpty() && !"sign".equals(k) && !"sign_type".equals(k)) {
                data.put(k, v);
            }
        });
        return verifySignature(data, sign);
    }

    /** 校验回跳 / 通知参数签名，并核对回传金额与订单金额一致 */
    public boolean verifyReturnParams(Map<String, String> params, BigDecimal expectedAmount) {
        if (!verifyReturnParams(params) || expectedAmount == null) {
            return false;
        }
        String total = params == null ? null : params.get("total_amount");
        if (!notBlank(total)) {
            return false;
        }
        try {
            return new BigDecimal(total.trim()).compareTo(expectedAmount) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean verifySignature(Map<String, String> data, String sign) {
        return verifySignature(signContent(data), sign);
    }

    private boolean verifySignature(String content, String sign) {
        if (!canVerifySign() || content == null || !notBlank(sign)) {
            return false;
        }
        try {
            PublicKey key = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(cleanKey(alipayPublicKeyBase64))));
            Signature verifier = Signature.getInstance("SHA256WithRSA");
            verifier.initVerify(key);
            verifier.update(content.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(sign));
        } catch (Exception e) {
            log.warn("支付宝验签失败：{}", e.getMessage());
            return false;
        }
    }

    private TreeMap<String, String> baseParams(String method, Map<String, Object> biz) {
        TreeMap<String, String> params = new TreeMap<>();
        params.put("app_id", appId);
        params.put("method", method);
        params.put("format", "JSON");
        params.put("charset", "utf-8");
        params.put("sign_type", signType);
        params.put("timestamp", LocalDateTime.now().format(TS_FMT));
        params.put("version", "1.0");
        try {
            params.put("biz_content", objectMapper.writeValueAsString(biz));
        } catch (Exception e) {
            throw new IllegalStateException("构造支付参数失败");
        }
        return params;
    }

    private String signContent(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((k, v) -> {
            if (v == null || v.isEmpty() || "sign".equals(k)) {
                return;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(k).append('=').append(v);
        });
        return sb.toString();
    }

    private String sign(String content) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(cleanKey(privateKeyBase64));
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
            Signature signer = Signature.getInstance("SHA256WithRSA");
            signer.initSign(key);
            signer.update(content.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            log.warn("支付宝请求加签失败：{}", e.getMessage());
            throw new IllegalStateException("支付签名失败，请检查支付宝私钥配置");
        }
    }

    /** 生成 URL 编码后的参数串；注意不能过滤 sign —— 交易查询等 POST 请求的签名需要放在表单体里 */
    private String encodedParams(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((k, v) -> {
            if (v == null || v.isEmpty()) {
                return;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(encode(k)).append('=').append(encode(v));
        });
        return sb.toString();
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String cleanKey(String key) {
        return key == null ? "" : key.replaceAll("\\s", "")
                .replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", "");
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException("支付宝沙箱未配置");
        }
    }

    private boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
