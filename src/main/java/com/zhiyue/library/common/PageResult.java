package com.zhiyue.library.common;

import lombok.Data;

import java.util.List;

/**
 * 分页响应结构
 */
@Data
public class PageResult<T> {

    private long total;
    private int page;
    private int size;
    private int pages;
    private List<T> list;

    public static <T> PageResult<T> of(long total, int page, int size, List<T> list) {
        PageResult<T> result = new PageResult<>();
        result.total = total;
        result.page = page;
        result.size = size;
        result.list = list;
        result.pages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return result;
    }
}
