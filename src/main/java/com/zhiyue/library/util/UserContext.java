package com.zhiyue.library.util;

import com.zhiyue.library.entity.User;

/**
 * 当前登录用户上下文：AuthInterceptor 在请求进入时写入，请求结束时清理。
 */
public final class UserContext {

    private static final ThreadLocal<User> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(User user) {
        HOLDER.set(user);
    }

    public static User get() {
        return HOLDER.get();
    }

    public static Long userId() {
        User user = HOLDER.get();
        return user == null ? null : user.getId();
    }

    public static String username() {
        User user = HOLDER.get();
        return user == null ? null : user.getUsername();
    }

    public static boolean isAdmin() {
        User user = HOLDER.get();
        return user != null && "ADMIN".equals(user.getRole());
    }

    public static void clear() {
        HOLDER.remove();
    }
}
