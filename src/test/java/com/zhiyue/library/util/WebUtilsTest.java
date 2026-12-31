package com.zhiyue.library.util;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebUtilsTest {

    @Test
    void pathWithinAppStripsContextPath() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/library");
        request.setRequestURI("/library/api/auth/password");
        assertEquals("/api/auth/password", WebUtils.pathWithinApp(request));
    }

    @Test
    void pathWithinAppKeepsRootContextPath() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("");
        request.setRequestURI("/api/books");
        assertEquals("/api/books", WebUtils.pathWithinApp(request));
    }

    @Test
    void pathWithinAppHandlesEmptyAndMissingRequest() {
        assertEquals("", WebUtils.pathWithinApp(null));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/library");
        request.setRequestURI("/library");
        assertEquals("/", WebUtils.pathWithinApp(request));
    }
}
