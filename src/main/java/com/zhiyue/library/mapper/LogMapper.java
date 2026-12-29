package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.SysLog;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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

    /** 运行监控：时间窗口内的调用总量、失败数、平均耗时、最大耗时 */
    Map<String, Object> callOverview(@Param("since") LocalDateTime since);

    /** 运行监控：按业务模块统计调用量 */
    List<Map<String, Object>> moduleStats(@Param("since") LocalDateTime since);

    /** 运行监控：平均耗时最高的操作 TOP N */
    List<Map<String, Object>> slowActions(@Param("since") LocalDateTime since);

    /** 运行监控：按小时统计调用量 */
    List<Map<String, Object>> hourlyCalls(@Param("since") LocalDateTime since);
}
