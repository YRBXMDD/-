package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.Book;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface BookMapper {

    List<Book> findAllForExport();

    List<Book> findPage(@Param("keyword") String keyword,
                        @Param("categoryId") Long categoryId,
                        @Param("status") String status,
                        @Param("availableOnly") Boolean availableOnly,
                        @Param("sort") String sort,
                        @Param("offset") int offset,
                        @Param("size") int size);

    long countPage(@Param("keyword") String keyword,
                   @Param("categoryId") Long categoryId,
                   @Param("status") String status,
                   @Param("availableOnly") Boolean availableOnly);

    Book findById(@Param("id") Long id);

    /** 行级锁读取图书，用于编辑 / 删除时防止与并发借还造成库存快照过期 */
    Book findByIdForUpdate(@Param("id") Long id);

    Book findByIsbn(@Param("isbn") String isbn);

    int insert(Book book);

    int update(Book book);

    int deleteById(@Param("id") Long id);

    /** 借出时原子扣减库存并累加借阅次数（带 available_stock > 0 条件，防止超借） */
    int decreaseAvailable(@Param("id") Long id);

    /** 归还时恢复库存（不超过总库存） */
    int increaseAvailable(@Param("id") Long id);

    List<Book> findHot(@Param("limit") int limit);

    List<Map<String, Object>> countByCategory();

    long countByCategoryId(@Param("categoryId") Long categoryId);

    long countAll();

    long sumTotalStock();

    long sumAvailableStock();
}
