package com.zhiyue.library.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统操作日志（由 AOP 切面自动写入）
 */
@Data
public class SysLog {

    private Long id;
    private Long userId;
    private String username;
    private String module;
    private String action;
    /** Controller 方法全限定名 */
    private String method;
    private String requestUri;
    private String httpMethod;
    private String params;
    private String ip;
    private Long durationMs;
    /** 1-成功，0-失败 */
    private Integer success;
    private String errorMsg;
    private LocalDateTime createdAt;
}
