package com.zhiyue.library.util;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Web 请求辅助工具。
 * 安全约定：默认只信任 Servlet 容器给出的 remoteAddr，不采信客户端可伪造的
 * X-Forwarded-For / X-Real-IP；仅当显式开启 app.trust-proxy 且 remoteAddr 命中
 * 可信代理白名单时，才从转发头解析真实客户端 IP。
 */
public final class WebUtils {

    private static volatile boolean trustProxy = false;
    private static volatile Set<String> trustedProxies = Collections.emptySet();

    private WebUtils() {
    }

    /** 由 Spring 容器启动时根据配置注入 */
    public static void configure(boolean trustProxy, String trustedProxiesCsv) {
        WebUtils.trustProxy = trustProxy;
        if (trustedProxiesCsv == null || trustedProxiesCsv.isBlank()) {
            WebUtils.trustedProxies = Collections.emptySet();
        } else {
            WebUtils.trustedProxies = Arrays.stream(trustedProxiesCsv.split(","))
                    .map(String::trim)
                    .map(s -> s.toLowerCase(Locale.ROOT))
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toUnmodifiableSet());
        }
    }

    /** 获取客户端 IP：可信代理场景下解析转发头，否则直接使用 remoteAddr */
    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remote = normalize(request.getRemoteAddr());
        if (trustProxy && !trustedProxies.isEmpty() && trustedProxies.contains(remote)) {
            String forwarded = firstValidIp(request.getHeader("X-Forwarded-For"));
            if (forwarded != null) {
                return forwarded;
            }
            String realIp = normalize(request.getHeader("X-Real-IP"));
            if (isPlausibleIp(realIp)) {
                return realIp;
            }
        }
        return remote;
    }

    private static String firstValidIp(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        for (String part : header.split(",")) {
            String candidate = normalize(part);
            if (isPlausibleIp(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String normalize(String ip) {
        if (ip == null) {
            return "unknown";
        }
        String value = ip.trim();
        if ("unknown".equalsIgnoreCase(value) || value.isEmpty()) {
            return "unknown";
        }
        // 去掉 IPv6  zone id 与 IPv4-mapped IPv6 前缀，统一格式便于白名单匹配
        int percent = value.indexOf('%');
        if (percent >= 0) {
            value = value.substring(0, percent);
        }
        if (value.toLowerCase(Locale.ROOT).startsWith("::ffff:")) {
            value = value.substring(7);
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private static boolean isPlausibleIp(String ip) {
        if (ip == null || "unknown".equals(ip) || ip.isEmpty()) {
            return false;
        }
        if (ip.indexOf(':') >= 0) {
            return ip.matches("[0-9a-f:.]+");
        }
        String[] parts = ip.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3 || !part.chars().allMatch(Character::isDigit)) {
                return false;
            }
            if (Integer.parseInt(part) > 255) {
                return false;
            }
        }
        return true;
    }
}
