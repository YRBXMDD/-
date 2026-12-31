package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.FinePayment;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface FinePaymentMapper {

    int insert(FinePayment payment);

    FinePayment findByOutTradeNo(@Param("outTradeNo") String outTradeNo);

    /** 某条借阅记录最近一次缴费单（任意状态） */
    FinePayment findLatestByRecord(@Param("recordId") Long recordId);

    /** 某条借阅记录已支付的缴费单（已结清则非空） */
    FinePayment findPaidByRecord(@Param("recordId") Long recordId);

    /** 待支付 → 已支付（带状态条件，幂等） */
    int markPaid(@Param("outTradeNo") String outTradeNo, @Param("tradeNo") String tradeNo);

    List<FinePayment> findByUser(@Param("userId") Long userId);

    List<FinePayment> findAllForExport();

    Map<String, Object> financeOverview();

    /** 指定时间之后创建、仍未支付的支付宝沙箱缴费单（用于对账补偿 / 定时同步） */
    List<FinePayment> findPendingAlipay(@Param("since") LocalDateTime since, @Param("limit") int limit);
}
