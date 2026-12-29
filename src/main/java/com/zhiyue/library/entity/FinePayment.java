package com.zhiyue.library.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 逾期罚金缴费单（借阅记录 1:N 缴费单）
 */
@Data
public class FinePayment {

    private Long id;
    private Long borrowRecordId;
    private Long userId;
    private String outTradeNo;
    private BigDecimal amount;
    /** ALIPAY_SANDBOX 支付宝沙箱 / MOCK 本地模拟收银台 */
    private String channel;
    /** UNPAID 待支付 / PAID 已支付 / CLOSED 已关闭 */
    private String status;
    private String tradeNo;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 关联查询展示字段 */
    private String bookTitle;
    private String realName;
    private String username;
}
