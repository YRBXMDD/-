package com.zhiyue.library.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthInterceptorTest {

    private static final String DEMO_ADMIN_HASH = "$2a$10$oIYZ7crr7DbVYeM.80/8/etzA384u4gIOQMUsczyU9dvRnOe9DIwy";

    private UserMapper userMapper;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        User fresh = new User();
        fresh.setId(1L);
        fresh.setUsername("admin");
        fresh.setRole("ADMIN");
        fresh.setStatus(1);
        fresh.setPassword(DEMO_ADMIN_HASH);
        when(userMapper.findById(1L)).thenReturn(fresh);
    }

    @AfterEach
    void tearDown() {
        com.zhiyue.library.util.UserContext.clear();
    }

    private MockHttpServletRequest request(String uri, String contextPath) {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", uri);
        request.setContextPath(contextPath);
        request.setRequestURI(uri);
        User sessionUser = new User();
        sessionUser.setId(1L);
        sessionUser.setUsername("admin");
        sessionUser.setRole("ADMIN");
        request.getSession().setAttribute(AuthInterceptor.SESSION_USER, sessionUser);
        request.getSession().setAttribute(AuthInterceptor.SESSION_PASSWORD_HASH, DEMO_ADMIN_HASH);
        return request;
    }

    @Test
    void forcePasswordChangeAllowsPasswordApiUnderLibraryContext() throws Exception {
        AuthInterceptor interceptor = new AuthInterceptor(new ObjectMapper(), userMapper, true);
        MockHttpServletRequest request = request("/library/api/auth/password", "/library");
        MockHttpServletResponse response = new MockHttpServletResponse();
        // 非 HandlerMethod 处理器，跳过 @RequireRole 校验，只验证改密白名单
        boolean allowed = interceptor.preHandle(request, response, new Object());
        assertTrue(allowed);
        assertEquals(200, response.getStatus());
    }

    @Test
    void forcePasswordChangeStillBlocksBusinessApiUnderLibraryContext() throws Exception {
        AuthInterceptor interceptor = new AuthInterceptor(new ObjectMapper(), userMapper, true);
        MockHttpServletRequest request = request("/library/api/books", "/library");
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean allowed = interceptor.preHandle(request, response, new Object());
        assertFalse(allowed);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("首次登录请修改默认密码"));
    }

    @Test
    void forcePasswordChangeAllowsPasswordApiUnderRootContext() throws Exception {
        AuthInterceptor interceptor = new AuthInterceptor(new ObjectMapper(), userMapper, true);
        MockHttpServletRequest request = request("/api/auth/password", "");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(request, response, new Object()));
    }
}
