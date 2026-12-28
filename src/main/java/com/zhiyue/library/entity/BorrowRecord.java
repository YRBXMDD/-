package com.zhiyue.library.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 借阅记录（核心业务实体：读者 - 图书 - 借阅记录）
 */
@Data
public class BorrowRecord {

    private Long id;
    private Long userId;
    private Long bookId;

    /** 关联查询字段 */
    private String username;
    private String realName;
    private String bookTitle;
    private String bookIsbn;
    private String bookAuthor;
    private String bookCover;

    private LocalDate borrowDate;
    private LocalDate dueDate;
    private LocalDate returnDate;

    /** BORROWED-借阅中，RETURNED-已归还，OVERDUE-已逾期 */
    private String status;

    private Integer renewCount;
    private BigDecimal fine;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 逾期天数（派生字段）：未归还时按今天计算，已归还时按归还日计算
     */
    public long getOverdueDays() {
        if (dueDate == null) {
            return 0;
        }
        LocalDate end = returnDate != null ? returnDate : LocalDate.now();
        long days = ChronoUnit.DAYS.between(dueDate, end);
        return Math.max(days, 0);
    }
}
