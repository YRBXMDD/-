package com.zhiyue.library.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.util.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 登录校验 + 角色权限校验拦截器。
 * 1. 从 Session 中取出登录用户，写入 UserContext；
 * 2. 若 Controller 类或方法标注了 @RequireRole，则校验当前用户角色是否在允许列表中。
 */
public class AuthInterceptor implements HandlerInterceptor {

    public static final String SESSION_USER = "LOGIN_USER";

    private final ObjectMapper objectMapper;

    public AuthInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession(false);
        User user = session == null ? null : (User) session.getAttribute(SESSION_USER);
        if (user == null) {
            writeJson(response, 401, "登录状态已失效，请重新登录");
            return false;
        }

        if (handler instanceof HandlerMethod handlerMethod) {
            RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
            if (requireRole == null) {
                requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
            }
            if (requireRole != null) {
                String role = user.getRole();
                boolean allowed = Arrays.stream(requireRole.value()).anyMatch(r -> r.equals(role));
                if (!allowed) {
                    writeJson(response, 403, "无权访问该功能");
                    return false;
                }
            }
        }

        UserContext.set(user);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private void writeJson(HttpServletResponse response, int code, String message) throws Exception {
        response.setStatus(code);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), Result.fail(code, message));
    }
}
