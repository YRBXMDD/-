package com.zhiyue.library.filter;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class CsrfFilterTest {

    private MockHttpServletRequest request(String uri, String contextPath) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setContextPath(contextPath);
        request.setRequestURI(uri);
        return request;
    }

    @Test
    void rejectsCrossSiteWriteUnderLibraryContext() throws Exception {
        MockHttpServletRequest request = request("/library/api/books", "/library");
        request.addHeader("Origin", "https://evil.example.com");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new CsrfFilter(true).doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void rejectsCrossSiteWriteUnderRootContext() throws Exception {
        MockHttpServletRequest request = request("/api/books", "");
        request.addHeader("Origin", "https://evil.example.com");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new CsrfFilter(true).doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void allowsSameOriginWriteUnderLibraryContext() throws Exception {
        MockHttpServletRequest request = request("/library/api/books", "/library");
        request.addHeader("Origin", "http://localhost");
        request.addHeader("Sec-Fetch-Site", "same-origin");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new CsrfFilter(true).doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void allowsNonApiPostWithoutOriginHeader() throws Exception {
        MockHttpServletRequest request = request("/library/index.html", "/library");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new CsrfFilter(true).doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }
}
