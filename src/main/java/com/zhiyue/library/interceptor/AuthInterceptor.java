package com.zhiyue.library.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.UserMapper;
import com.zhiyue.library.util.UserContext;
import com.zhiyue.library.util.WebUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.Set;

/**
 * 登录校验 + 角色权限校验拦截器。
 * 1. 从 Session 取出登录用户后，实时回查数据库校验账号仍存在且处于启用状态（禁用 / 删除立即生效），
 *    并把最新的角色同步回 Session，避免权限变更后旧会话继续越权；
 * 2. 若 Controller 类或方法标注了 @RequireRole，则校验当前用户角色是否在允许列表中。
 */
public class AuthInterceptor implements HandlerInterceptor {

    public static final String SESSION_USER = "LOGIN_USER";
    /** 登录时绑定的密码哈希快照，用于密码变更后即时失效旧会话 */
    public static final String SESSION_PASSWORD_HASH = "LOGIN_PWD_HASH";
    /** 初始化脚本中的默认演示密码 BCrypt 哈希，用于生产强制首次改密判定 */
    private static final Set<String> DEFAULT_DEMO_HASHES = Set.of(
            "$2a$10$oIYZ7crr7DbVYeM.80/8/etzA384u4gIOQMUsczyU9dvRnOe9DIwy",
            "$2a$10$5TKJrAGpOe2MUMhuQ7FhGOoxFUvKr5wNoVf9HX/p1/j/xeeDTPsNW");

    private final ObjectMapper objectMapper;
    private final UserMapper userMapper;
    private final boolean forcePasswordChange;

    public AuthInterceptor(ObjectMapper objectMapper, UserMapper userMapper, boolean forcePasswordChange) {
        this.objectMapper = objectMapper;
        this.userMapper = userMapper;
        this.forcePasswordChange = forcePasswordChange;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession(false);
        User sessionUser = session == null ? null : (User) session.getAttribute(SESSION_USER);
        if (sessionUser == null || sessionUser.getId() == null) {
            writeJson(response, 401, "登录状态已失效，请重新登录");
            return false;
        }

        // 实时校验账号状态与角色：管理员禁用账号或调整角色后，旧会话立即生效，无需等待会话过期
        User fresh = userMapper.findById(sessionUser.getId());
        if (fresh == null || fresh.getStatus() == null || fresh.getStatus() != 1) {
            session.invalidate();
            writeJson(response, 401, "账号已被禁用或不存在，请重新登录");
            return false;
        }
        // 本人改密或管理员重置密码后，旧会话立即失效
        String currentHash = fresh.getPassword();
        String boundHash = (String) session.getAttribute(SESSION_PASSWORD_HASH);
        if (boundHash != null && !boundHash.equals(currentHash)) {
            session.invalidate();
            writeJson(response, 401, "密码已变更，请重新登录");
            return false;
        }
        fresh.setPassword(null);
        session.setAttribute(SESSION_USER, fresh);

        if (handler instanceof HandlerMethod handlerMethod) {
            RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
            if (requireRole == null) {
                requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
            }
            if (requireRole != null) {
                String role = fresh.getRole();
                boolean allowed = Arrays.stream(requireRole.value()).anyMatch(r -> r.equals(role));
                if (!allowed) {
                    writeJson(response, 403, "无权访问该功能");
                    return false;
                }
            }
        }

        if (forcePasswordChange && currentHash != null
                && DEFAULT_DEMO_HASHES.contains(currentHash)) {
            String uri = WebUtils.pathWithinApp(request);
            if (!"/api/auth/password".equals(uri) && !"/api/auth/me".equals(uri)
                    && !"/api/auth/logout".equals(uri)) {
                writeJson(response, 403, "首次登录请修改默认密码");
                return false;
            }
        }

        UserContext.set(fresh);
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
