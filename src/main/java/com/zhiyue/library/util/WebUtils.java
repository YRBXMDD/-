package com.zhiyue.library.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Web 请求辅助工具
 */
public final class WebUtils {

    private WebUtils() {
    }

    /** 获取客户端 IP：优先 X-Forwarded-For / X-Real-IP，其次 remoteAddr */
    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        return request.getRemoteAddr();
    }
}
