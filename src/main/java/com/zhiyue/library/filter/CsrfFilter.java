package com.zhiyue.library.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * 跨站请求伪造（CSRF）基础防护：
 * 1. 对 /api/** 写请求校验 Sec-Fetch-Site 与 Origin，拒绝跨站请求；
 * 2. 仅在请求带浏览器跨站信号时拦截，兼容 curl / Postman / 自动化接口联调；
 * 3. 与 SameSite=Lax 会话 Cookie 共同构成双保险。
 */
public class CsrfFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(CsrfFilter.class);
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase(Locale.ROOT);
        if (!SAFE_METHODS.contains(method) && request.getRequestURI().startsWith("/api/")) {
            String fetchSite = request.getHeader("Sec-Fetch-Site");
            if ("cross-site".equalsIgnoreCase(fetchSite)) {
                reject(response, "跨站请求已被拒绝");
                return;
            }
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.isBlank() && !isSameOrigin(request, origin)) {
                log.warn("拒绝跨站写请求：Origin={} URI={}", origin, request.getRequestURI());
                reject(response, "跨站请求已被拒绝");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private boolean isSameOrigin(HttpServletRequest request, String origin) {
        try {
            URI o = URI.create(origin.trim());
            String scheme = request.getScheme();
            if (scheme == null || o.getScheme() == null || o.getHost() == null) {
                return false;
            }
            int reqPort = effectivePort(scheme, request.getServerPort());
            int originPort = effectivePort(o.getScheme(), o.getPort());
            if (reqPort < 0 || originPort < 0) {
                return false;
            }
            return scheme.equalsIgnoreCase(o.getScheme())
                    && request.getServerName().equalsIgnoreCase(o.getHost())
                    && reqPort == originPort;
        } catch (Exception e) {
            return false;
        }
    }

    private int effectivePort(String scheme, int port) {
        if (port > 0) {
            return port;
        }
        if ("http".equalsIgnoreCase(scheme)) {
            return 80;
        }
        if ("https".equalsIgnoreCase(scheme)) {
            return 443;
        }
        return -1;
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":403,\"message\":\"" + message + "\"}");
    }
}
