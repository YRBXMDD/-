package com.zhiyue.library.common;

/**
 * 分页参数规范化
 */
public final class PageUtils {

    /** 页码上限：避免 (page - 1) * size 整型溢出得到负 offset，进而拼出非法 LIMIT 触发 SQL 异常 */
    public static final int MAX_PAGE = 100_000;

    private PageUtils() {
    }

    public static int page(Integer page) {
        if (page == null || page < 1) {
            return 1;
        }
        return Math.min(page, MAX_PAGE);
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
