package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.BookReserve;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface BookReserveMapper {

    int insert(BookReserve reserve);

    BookReserve findById(@Param("id") Long id);

    BookReserve findActiveByUserAndBook(@Param("userId") Long userId, @Param("bookId") Long bookId);

    List<BookReserve> findByUser(@Param("userId") Long userId, @Param("limit") int limit);

    List<BookReserve> findAllForAdmin(@Param("limit") int limit);

    /** 取某本书最早一条有效预约 */
    BookReserve findFirstActiveByBook(@Param("bookId") Long bookId);

    long countActiveByBook(@Param("bookId") Long bookId);

    int updateStatus(@Param("id") Long id, @Param("status") String status);

    /** 过期清理：WAITING 且 expires_at < now → EXPIRED */
    int expireWaiting(@Param("now") LocalDateTime now);

    /** 清理指定用户对指定图书的过期预约，避免唯一约束阻塞新预约 */
    int expireByUserAndBook(@Param("userId") Long userId, @Param("bookId") Long bookId,
                            @Param("now") LocalDateTime now);
}
