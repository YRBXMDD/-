package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.SysNotify;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysNotifyMapper {

    int insert(SysNotify notify);

    List<SysNotify> findByUser(@Param("userId") Long userId, @Param("limit") int limit);

    long countUnread(@Param("userId") Long userId);

    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    int markAllRead(@Param("userId") Long userId);

    /** 去重检查：同一借阅/预约记录的同类型提醒是否已生成 */
    long countDuplicate(@Param("borrowRecordId") Long borrowRecordId,
                        @Param("reserveId") Long reserveId,
                        @Param("type") String type);
}
