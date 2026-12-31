package com.zhiyue.library.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiyue.library.dto.LoginRequest;
import com.zhiyue.library.dto.UserSaveRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationLogAspectTest {

    private final OperationLogAspect aspect = new OperationLogAspect(null, new ObjectMapper());

    @Test
    void masksPasswordEvenWhenItContainsQuotes() {
        LoginRequest req = new LoginRequest();
        req.setUsername("admin");
        req.setPassword("abc\"def\"xyz");

        String json = aspect.serializeArgs(new Object[]{req});

        assertNotNull(json);
        assertTrue(json.contains("\"username\":\"admin\""));
        assertTrue(json.contains("\"password\":\"******\""));
        assertFalse(json.contains("def"));
        assertFalse(json.contains("xyz"));
    }

    @Test
    void masksPhoneEmailAndCaptchaFields() {
        UserSaveRequest req = new UserSaveRequest();
        req.setUsername("reader02");
        req.setPassword("secret123");
        req.setRealName("张三");
        req.setPhone("13800138000");
        req.setEmail("reader@example.com");
        req.setRole("READER");
        req.setStatus(1);

        String json = aspect.serializeArgs(new Object[]{req});

        assertNotNull(json);
        assertTrue(json.contains("\"phone\":\"******\""));
        assertTrue(json.contains("\"email\":\"******\""));
        assertTrue(json.contains("\"password\":\"******\""));
        assertFalse(json.contains("13800138000"));
        assertFalse(json.contains("reader@example.com"));
        assertFalse(json.contains("secret123"));
        assertTrue(json.contains("\"realName\":\"张三\""));
    }
}
