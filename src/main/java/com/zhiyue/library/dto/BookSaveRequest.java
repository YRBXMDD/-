package com.zhiyue.library.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 图书新增 / 修改请求体（与实体解耦，避免直接绑定数据库实体） */
@Data
public class BookSaveRequest {

    private String isbn;
    private String title;
    private String author;
    private String publisher;
    private LocalDate publishDate;
    private Long categoryId;
    private BigDecimal price;
    private Integer totalStock;
    private String status;
    private String coverUrl;
    private String description;
}
