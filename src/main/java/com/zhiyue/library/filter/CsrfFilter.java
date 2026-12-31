package com.zhiyue.library.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.zhiyue.library.util.WebUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * 跨站请求伪造（CSRF）基础防护：
 * 1. 对 /api/** 写请求校验 Sec-Fetch-Site 与 Origin/Referer，拒绝跨站请求；
 * 2. 严格模式（生产推荐）拒绝缺失来源头的写请求；非严格模式兼容 curl / Postman / 自动化联调；
 * 3. 优先采信浏览器 Sec-Fetch-Site: same-origin，避免 HTTPS 反向代理下 scheme/host 误判；
 * 4. 与 SameSite=Lax 会话 Cookie 共同构成双保险。
 */
public class CsrfFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(CsrfFilter.class);
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private final boolean strict;

    public CsrfFilter() {
        this(false);
    }

    public CsrfFilter(boolean strict) {
        this.strict = strict;
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase(Locale.ROOT);
        // 使用去掉上下文路径后的应用内路径，确保部署为 /library 等非 ROOT 上下文时同样生效
        if (!SAFE_METHODS.contains(method) && WebUtils.pathWithinApp(request).startsWith("/api/")) {
            String fetchSite = request.getHeader("Sec-Fetch-Site");
            if ("cross-site".equalsIgnoreCase(fetchSite)) {
                reject(response, "跨站请求已被拒绝");
                return;
            }
            String origin = request.getHeader("Origin");
            boolean hasOrigin = origin != null && !origin.isBlank();
            if (hasOrigin && !isSameOrigin(request, origin, fetchSite)) {
                log.warn("拒绝跨站写请求：Origin={} URI={}", origin, request.getRequestURI());
                reject(response, "跨站请求已被拒绝");
                return;
            }
            // 旧浏览器可能不发送 Sec-Fetch-Site，补充 Referer 同源校验
            String referer = request.getHeader("Referer");
            boolean hasReferer = referer != null && !referer.isBlank();
            if (hasReferer && !isSameOrigin(request, referer, fetchSite)) {
                log.warn("拒绝跨站写请求：Referer={} URI={}", referer, request.getRequestURI());
                reject(response, "跨站请求已被拒绝");
                return;
            }
            if (strict && !hasOrigin && !hasReferer && !"same-origin".equalsIgnoreCase(fetchSite)) {
                log.warn("拒绝缺失来源头的写请求：URI={}", request.getRequestURI());
                reject(response, "缺少同源校验信息，请求已被拒绝");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private boolean isSameOrigin(HttpServletRequest request, String origin, String fetchSite) {
        // 现代浏览器已判定同源，避免反向代理 TLS 终止导致容器 scheme/serverName 失真
        if ("same-origin".equalsIgnoreCase(fetchSite)) {
            return true;
        }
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
