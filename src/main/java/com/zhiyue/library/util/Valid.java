package com.zhiyue.library.util;

import com.zhiyue.library.common.BusinessException;

import java.util.regex.Pattern;

/**
 * 轻量参数校验工具
 */
public final class Valid {

    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
    private static final Pattern USERNAME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{2,19}$");

    private Valid() {
    }

    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new BusinessException(message);
        }
    }

    public static String notBlank(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException(label + "不能为空");
        }
        return value.trim();
    }

    public static String requireText(String value, String label, int min, int max) {
        String v = notBlank(value, label);
        if (v.length() < min || v.length() > max) {
            throw new BusinessException(label + "长度需为 " + min + "~" + max + " 个字符");
        }
        return v;
    }

    public static String username(String value) {
        String v = notBlank(value, "用户名");
        if (!USERNAME.matcher(v).matches()) {
            throw new BusinessException("用户名需以字母开头，仅包含字母、数字、下划线，长度 3~20 位");
        }
        return v;
    }

    public static String password(String value) {
        String v = notBlank(value, "密码");
        if (v.length() < 6 || v.length() > 20) {
            throw new BusinessException("密码长度需为 6~20 位");
        }
        return v;
    }

    public static String optionalPhone(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String v = value.trim();
        if (!PHONE.matcher(v).matches()) {
            throw new BusinessException("手机号格式不正确");
        }
        return v;
    }

    public static String optionalEmail(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String v = value.trim();
        if (v.length() > 100 || !EMAIL.matcher(v).matches()) {
            throw new BusinessException("邮箱格式不正确");
        }
        return v;
    }
}
