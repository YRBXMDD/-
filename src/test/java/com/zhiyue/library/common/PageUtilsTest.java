package com.zhiyue.library.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PageUtilsTest {

    @Test
    void clampPageAndSize() {
        assertEquals(1, PageUtils.page(null));
        assertEquals(1, PageUtils.page(0));
        assertEquals(3, PageUtils.page(3));
        assertEquals(PageUtils.MAX_PAGE, PageUtils.page(Integer.MAX_VALUE));
        assertEquals(10, PageUtils.size(null));
        assertEquals(100, PageUtils.size(1000));
    }

    @Test
    void offsetNeverOverflows() {
        int offset = PageUtils.offset(PageUtils.page(Integer.MAX_VALUE), PageUtils.size(Integer.MAX_VALUE));
        assertTrue(offset > 0);
        assertEquals(9_999_900, offset);
    }
}
