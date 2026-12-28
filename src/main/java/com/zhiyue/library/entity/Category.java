package com.zhiyue.library.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 图书分类
 */
@Data
public class Category {

    private Long id;
    private String name;
    private String code;
    private String description;
    private Integer sortOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 聚合字段：该分类下的图书种数 */
    private Integer bookCount;
}
