package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.SysLog;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

public interface LogMapper {

    int insert(SysLog log);

    /** 删除早于指定日期的历史日志（用于定期归档清理） */
    int deleteBefore(@Param("cutoff") LocalDate cutoff);

    List<SysLog> findPage(@Param("keyword") String keyword,
                          @Param("success") Integer success,
                          @Param("dateFrom") LocalDate dateFrom,
                          @Param("dateTo") LocalDate dateTo,
                          @Param("offset") int offset,
                          @Param("size") int size);

    long countPage(@Param("keyword") String keyword,
                   @Param("success") Integer success,
                   @Param("dateFrom") LocalDate dateFrom,
                   @Param("dateTo") LocalDate dateTo);
}
