package com.zhiyue.library.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 图书预约单（无库存时预约，到书后提醒优先借阅） */
@Data
public class BookReserve {
    private Long id;
    private Long userId;
    private Long bookId;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private LocalDateTime fulfilledAt;

    /** 关联展示字段 */
    private String username;
    private String realName;
    private String bookTitle;
    private String bookIsbn;
    private String bookAuthor;
    private String bookCover;
}
