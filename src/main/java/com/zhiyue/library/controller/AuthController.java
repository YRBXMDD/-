package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.LoginRequest;
import com.zhiyue.library.dto.PasswordUpdateRequest;
import com.zhiyue.library.dto.ProfileUpdateRequest;
import com.zhiyue.library.dto.RegisterRequest;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.interceptor.AuthInterceptor;
import com.zhiyue.library.service.AuthService;
import com.zhiyue.library.util.UserContext;
import com.zhiyue.library.util.WebUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证与个人中心接口
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @LogOperation(module = "认证管理", action = "用户注册")
    public Result<User> register(@RequestBody RegisterRequest req) {
        return Result.ok("注册成功，请登录", authService.register(req));
    }

    @PostMapping("/login")
    @LogOperation(module = "认证管理", action = "用户登录")
    public Result<User> login(@RequestBody LoginRequest req, HttpServletRequest request) {
        User user = authService.login(req.getUsername(), req.getPassword(), WebUtils.clientIp(request));
        HttpSession oldSession = request.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }
        HttpSession session = request.getSession(true);
        session.setAttribute(AuthInterceptor.SESSION_USER, user);
        session.setMaxInactiveInterval(2 * 60 * 60);
        return Result.ok("登录成功", user);
    }

    @PostMapping("/logout")
    @LogOperation(module = "认证管理", action = "用户退出")
    public Result<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return Result.ok();
    }

    @GetMapping("/me")
    @LogOperation(module = "认证管理", action = "获取当前用户")
    public Result<User> me() {
        return Result.ok(authService.getById(UserContext.userId()));
    }

    @PutMapping("/profile")
    @LogOperation(module = "个人中心", action = "修改个人资料")
    public Result<User> updateProfile(@RequestBody ProfileUpdateRequest req, HttpServletRequest request) {
        User user = authService.updateProfile(UserContext.userId(), req);
        session(request).setAttribute(AuthInterceptor.SESSION_USER, user);
        return Result.ok("个人资料已更新", user);
    }

    @PutMapping("/password")
    @LogOperation(module = "个人中心", action = "修改密码")
    public Result<Void> changePassword(@RequestBody PasswordUpdateRequest req) {
        authService.changePassword(UserContext.userId(), req);
        return Result.ok("密码修改成功", null);
    }

    private HttpSession session(HttpServletRequest request) {
        return request.getSession(true);
    }
}
