package com.zhiyue.library.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 读者消息通知（到期提醒 / 逾期提醒 / 预约到书提醒） */
@Data
public class SysNotify {
    private Long id;
    private Long userId;
    private Long borrowRecordId;
    private Long reserveId;
    private String type;
    private String title;
    private String content;
    private Integer isRead;
    private LocalDateTime createdAt;
}
