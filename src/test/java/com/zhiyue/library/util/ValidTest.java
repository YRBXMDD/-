package com.zhiyue.library.util;

import com.zhiyue.library.common.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ValidTest {

    @Test
    void usernameFormat() {
        assertEquals("reader_01", Valid.username(" reader_01 "));
        assertThrows(BusinessException.class, () -> Valid.username("1abc"));
        assertThrows(BusinessException.class, () -> Valid.username("ab"));
        assertThrows(BusinessException.class, () -> Valid.username("abc!"));
    }

    @Test
    void passwordLength() {
        assertDoesNotThrow(() -> Valid.password("abc123"));
        assertThrows(BusinessException.class, () -> Valid.password("12345"));
        assertThrows(BusinessException.class, () -> Valid.password("x".repeat(21)));
    }

    @Test
    void optionalPhoneAndEmail() {
        assertNull(Valid.optionalPhone("  "));
        assertEquals("13800138000", Valid.optionalPhone("13800138000"));
        assertThrows(BusinessException.class, () -> Valid.optionalPhone("12345"));
        assertNull(Valid.optionalEmail(null));
        assertEquals("a@b.edu.cn", Valid.optionalEmail(" a@b.edu.cn "));
        assertThrows(BusinessException.class, () -> Valid.optionalEmail("not-an-email"));
    }

    @Test
    void requireTextLength() {
        assertEquals("余融斌", Valid.requireText(" 余融斌 ", "姓名", 2, 20));
        assertThrows(BusinessException.class, () -> Valid.requireText("余", "姓名", 2, 20));
    }
}
