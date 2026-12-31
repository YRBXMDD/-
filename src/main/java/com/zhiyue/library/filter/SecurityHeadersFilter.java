package com.zhiyue.library.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * 安全响应头过滤器：补充浏览器侧防护基线。
 * 1. X-Content-Type-Options / X-Frame-Options / Referrer-Policy / Permissions-Policy；
 * 2. Content-Security-Policy：前端为同源静态 SPA（无外部 CDN、无内联脚本），
 *    故限制 script-src 'self'；运行时存在内联 style 属性，style-src 保留 'unsafe-inline'，
 *    图片允许 data:（站点图标使用内联 SVG data URI）。
 * 与 CsrfFilter、SameSite=Lax 会话 Cookie 共同构成 Web 安全基线。
 */
public class SecurityHeadersFilter implements Filter {

    private static final String CSP = "default-src 'self'; "
            + "script-src 'self'; "
            + "style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; "
            + "font-src 'self'; "
            + "connect-src 'self'; "
            + "object-src 'none'; "
            + "base-uri 'self'; "
            + "form-action 'self'; "
            + "frame-ancestors 'none'";

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        if (res instanceof HttpServletResponse response) {
            // 页面与前端脚本禁用强缓存，避免部署后旧脚本与新脚本混用
            if (req instanceof HttpServletRequest request) {
                String path = request.getRequestURI();
                if (path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".html")
                        || path.endsWith("/")) {
                    response.setHeader("Cache-Control", "no-cache");
                }
            }
            response.setHeader("Content-Security-Policy", CSP);
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setHeader("X-Frame-Options", "DENY");
            response.setHeader("Referrer-Policy", "same-origin");
            response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        }
        chain.doFilter(req, res);
    }
}
