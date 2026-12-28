package com.zhiyue.library.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 图书
 */
@Data
public class Book {

    private Long id;
    private String isbn;
    private String title;
    private String author;
    private String publisher;
    private LocalDate publishDate;
    private Long categoryId;
    private String categoryName;
    private BigDecimal price;
    private Integer totalStock;
    private Integer availableStock;
    private String coverUrl;
    private String description;

    /** ON_SHELF-在架可借，OFF_SHELF-已下架 */
    private String status;

    /** 历史累计借阅次数（用于热门排行） */
    private Integer borrowCount;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
