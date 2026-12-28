package com.zhiyue.library.common;

/**
 * 分页参数规范化
 */
public final class PageUtils {

    private PageUtils() {
    }

    public static int page(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    public static int size(Integer size) {
        if (size == null || size < 1) {
            return 10;
        }
        return Math.min(size, 100);
    }

    public static int offset(int page, int size) {
        return (page - 1) * size;
    }
}
