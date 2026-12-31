package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptServiceTest {

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService();
        ReflectionTestUtils.setField(service, "maxFail", 3);
        ReflectionTestUtils.setField(service, "lockMinutes", 10);
    }

    @Test
    void locksAfterConsecutiveFailures() {
        for (int i = 0; i < 3; i++) {
            assertDoesNotThrow(() -> service.checkAllowed("reader", "127.0.0.1"));
            service.recordFailure("reader", "127.0.0.1");
        }
        assertThrows(BusinessException.class, () -> service.checkAllowed("reader", "127.0.0.1"));
        assertDoesNotThrow(() -> service.checkAllowed("other", "127.0.0.1"));
        service.reset("reader", "127.0.0.1");
        assertDoesNotThrow(() -> service.checkAllowed("reader", "127.0.0.1"));
    }

    @Test
    void locksIpAfterUsernameRotation() {
        for (int i = 0; i < 9; i++) {
            service.recordFailure("user" + i, "10.0.0.1");
        }
        assertThrows(BusinessException.class, () -> service.checkAllowed("brandNew", "10.0.0.1"));
        assertDoesNotThrow(() -> service.checkAllowed("reader", "10.0.0.2"));
    }

    @Test
    void limitsRegistrationPerIp() {
        for (int i = 0; i < 5; i++) {
            assertDoesNotThrow(() -> service.checkRegisterAllowed("10.0.0.9"));
            service.recordRegister("10.0.0.9");
        }
        assertThrows(BusinessException.class, () -> service.checkRegisterAllowed("10.0.0.9"));
        assertDoesNotThrow(() -> service.checkRegisterAllowed("10.0.0.10"));
    }
}
