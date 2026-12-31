package com.zhiyue.library.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlipaySandboxClientTest {

    private static KeyPair keyPair;

    @BeforeAll
    static void initKeys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
    }

    private static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static String sign(String content) throws Exception {
        Signature signer = Signature.getInstance("SHA256WithRSA");
        signer.initSign(keyPair.getPrivate());
        signer.update(content.getBytes(StandardCharsets.UTF_8));
        return b64(signer.sign());
    }

    private static AlipaySandboxClient newClient() {
        AlipaySandboxClient client = new AlipaySandboxClient(new ObjectMapper());
        ReflectionTestUtils.setField(client, "appId", "2021000000000001");
        ReflectionTestUtils.setField(client, "privateKeyBase64", b64(keyPair.getPrivate().getEncoded()));
        ReflectionTestUtils.setField(client, "alipayPublicKeyBase64", b64(keyPair.getPublic().getEncoded()));
        return client;
    }

    private static final String SUCCESS_NODE = "{\"code\":\"10000\",\"msg\":\"Success\",\"out_trade_no\":\"FP1001\","
            + "\"trade_no\":\"2026123122001234567890\",\"trade_status\":\"TRADE_SUCCESS\",\"total_amount\":\"2.00\"}";

    @Test
    void acceptsSuccessResponseSignedOverRawJsonNode() throws Exception {
        String body = "{\"alipay_trade_query_response\":" + SUCCESS_NODE + ",\"sign\":\"" + sign(SUCCESS_NODE) + "\"}";

        Map<String, Object> result = newClient().parseTradeResponse(body, "FP1001");

        assertEquals("10000", result.get("code"));
        assertEquals("TRADE_SUCCESS", result.get("tradeStatus"));
        assertEquals("2026123122001234567890", result.get("tradeNo"));
        assertEquals("2.00", result.get("totalAmount"));
        assertEquals("FP1001", result.get("outTradeNo"));
    }

    @Test
    void rejectsResponseTamperedAfterSigning() throws Exception {
        String body = "{\"alipay_trade_query_response\":" + SUCCESS_NODE + ",\"sign\":\"" + sign(SUCCESS_NODE) + "\"}";
        String tampered = body.replace("\"total_amount\":\"2.00\"", "\"total_amount\":\"0.01\"");

        assertThrows(IllegalStateException.class, () -> newClient().parseTradeResponse(tampered, "FP1001"));
    }

    @Test
    void rejectsSuccessResponseWithoutSign() {
        String body = "{\"alipay_trade_query_response\":" + SUCCESS_NODE + "}";

        assertThrows(IllegalStateException.class, () -> newClient().parseTradeResponse(body, "FP1001"));
    }

    @Test
    void rejectsSuccessResponseWhenOutTradeNoMismatch() throws Exception {
        String body = "{\"alipay_trade_query_response\":" + SUCCESS_NODE + ",\"sign\":\"" + sign(SUCCESS_NODE) + "\"}";

        assertThrows(IllegalStateException.class, () -> newClient().parseTradeResponse(body, "FP9999"));
    }

    @Test
    void acceptsErrorResponseWithoutSignAndReturnsBusinessError() {
        String body = "{\"error_response\":{\"code\":\"40004\",\"msg\":\"Business Failed\","
                + "\"sub_code\":\"ACQ.TRADE_NOT_EXIST\",\"sub_msg\":\"交易不存在\"}}";

        Map<String, Object> result = newClient().parseTradeResponse(body, "FP1001");

        assertEquals("40004", result.get("code"));
        assertEquals("交易不存在", result.get("msg"));
        assertEquals("", result.get("tradeStatus"));
    }

    @Test
    void rejectsResponseWithForeignAppId() throws Exception {
        String node = "{\"code\":\"10000\",\"msg\":\"Success\",\"out_trade_no\":\"FP1001\",\"app_id\":\"2021999999999999\","
                + "\"trade_status\":\"TRADE_SUCCESS\",\"total_amount\":\"2.00\"}";
        String body = "{\"alipay_trade_query_response\":" + node + ",\"sign\":\"" + sign(node) + "\"}";

        assertThrows(IllegalStateException.class, () -> newClient().parseTradeResponse(body, "FP1001"));
    }

    @Test
    void extractResponseNodeKeepsBracesAndQuotesInsideStrings() {
        String body = "{\"alipay_trade_query_response\": {\"code\":\"10000\",\"memo\":\"a } brace { \\\"quoted\\\"\","
                + "\"nested\":{\"k\":\"v\"}} , \"sign\":\"x\"}";

        String raw = AlipaySandboxClient.extractResponseNode(body, "alipay_trade_query_response");

        assertTrue(raw.startsWith("{\"code\":\"10000\""));
        assertTrue(raw.endsWith("\"nested\":{\"k\":\"v\"}}"));
    }
}
