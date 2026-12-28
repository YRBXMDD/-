package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.BorrowRecord;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface BorrowMapper {

    int insert(BorrowRecord record);

    BorrowRecord findById(@Param("id") Long id);

    List<BorrowRecord> findPage(@Param("keyword") String keyword,
                                @Param("status") String status,
                                @Param("userId") Long userId,
                                @Param("offset") int offset,
                                @Param("size") int size);

    long countPage(@Param("keyword") String keyword,
                   @Param("status") String status,
                   @Param("userId") Long userId);

    int markReturned(@Param("id") Long id,
                     @Param("returnDate") LocalDate returnDate,
                     @Param("fine") BigDecimal fine,
                     @Param("remark") String remark);

    /** 条件更新：仅借阅中、未超过续借次数且未逾期的记录可续借（并发安全） */
    int renew(@Param("id") Long id, @Param("dueDate") LocalDate dueDate, @Param("maxRenew") int maxRenew);

    /** 把已到期未归还的记录标记为 OVERDUE */
    int markOverdue(@Param("today") LocalDate today);

    long countActiveByUser(@Param("userId") Long userId);

    long countActiveByUserAndBook(@Param("userId") Long userId, @Param("bookId") Long bookId);

    long countActiveByBook(@Param("bookId") Long bookId);

    long countByBook(@Param("bookId") Long bookId);

    long countByUser(@Param("userId") Long userId);

    long countByUserAndStatus(@Param("userId") Long userId, @Param("status") String status);

    long countByStatus(@Param("status") String status);

    long countAll();

    long countTodayBorrows(@Param("today") LocalDate today);

    List<Map<String, Object>> monthlyBorrowStats(@Param("start") LocalDate start);

    List<Map<String, Object>> monthlyReturnStats(@Param("start") LocalDate start);
}
