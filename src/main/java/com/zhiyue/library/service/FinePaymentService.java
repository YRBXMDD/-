package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.entity.FinePayment;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.FinePaymentMapper;
import com.zhiyue.library.util.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 逾期罚金在线缴纳：创建缴费单 → 支付（支付宝沙箱或本地模拟收银台）→ 回跳/查单确认 → 状态机落库。
 * 支付确认以"主动查单 + 金额/状态校验"为准（无需公网回调即可完成闭环），异步通知作为补充。
 */
@Service
public class FinePaymentService {

    private static final Logger log = LoggerFactory.getLogger(FinePaymentService.class);
    public static final String CHANNEL_ALIPAY = "ALIPAY_SANDBOX";
    public static final String CHANNEL_MOCK = "MOCK";

    private final FinePaymentMapper finePaymentMapper;
    private final BorrowMapper borrowMapper;
    private final AlipaySandboxClient alipaySandboxClient;

    public FinePaymentService(FinePaymentMapper finePaymentMapper, BorrowMapper borrowMapper,
                              AlipaySandboxClient alipaySandboxClient) {
        this.finePaymentMapper = finePaymentMapper;
        this.borrowMapper = borrowMapper;
        this.alipaySandboxClient = alipaySandboxClient;
    }

    /** 为本人某条已归还且有罚金的借阅记录创建（或复用）待支付缴费单 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(Long recordId, String baseUrl) {
        User user = requireLogin();
        BorrowRecord record = borrowMapper.findById(recordId);
        if (record == null) {
            throw new BusinessException(404, "借阅记录不存在");
        }
        if (!record.getUserId().equals(user.getId())) {
            throw new BusinessException(403, "只能为本人借阅记录缴纳罚金");
        }
        if (!"RETURNED".equals(record.getStatus())) {
            throw new BusinessException("图书归还后才可缴纳逾期罚金");
        }
        BigDecimal fine = record.getFine() == null ? BigDecimal.ZERO : record.getFine();
        if (fine.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("该借阅记录没有需要缴纳的罚金");
        }
        if (finePaymentMapper.findPaidByRecord(recordId) != null) {
            throw new BusinessException("该笔罚金已结清，无需重复缴纳");
        }

        FinePayment existing = finePaymentMapper.findLatestByRecord(recordId);
        FinePayment order;
        if (existing != null && "UNPAID".equals(existing.getStatus())) {
            order = existing;
        } else {
            order = new FinePayment();
            order.setBorrowRecordId(recordId);
            order.setUserId(user.getId());
            order.setOutTradeNo("FP" + recordId + System.currentTimeMillis()
                    + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
            order.setAmount(fine.setScale(2, RoundingMode.HALF_UP));
            order.setChannel(alipaySandboxClient.isConfigured() ? CHANNEL_ALIPAY : CHANNEL_MOCK);
            order.setStatus("UNPAID");
            finePaymentMapper.insert(order);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("outTradeNo", order.getOutTradeNo());
        result.put("recordId", recordId);
        result.put("bookTitle", record.getBookTitle());
        result.put("amount", order.getAmount());
        result.put("channel", order.getChannel());
        result.put("status", order.getStatus());
        result.put("mock", CHANNEL_MOCK.equals(order.getChannel()));
        if (CHANNEL_ALIPAY.equals(order.getChannel())) {
            String returnUrl = baseUrl + "/api/fines/alipay/return";
            result.put("payUrl", alipaySandboxClient.buildPagePayUrl(
                    order.getOutTradeNo(), order.getAmount(), "知阅图书馆-逾期罚金", returnUrl));
        } else {
            result.put("payUrl", null);
        }
        return result;
    }

    /** 本地模拟收银台确认支付（仅 MOCK 渠道订单可用；同一订单重复确认保持幂等） */
    @Transactional(rollbackFor = Exception.class)
    public FinePayment mockConfirm(String outTradeNo) {
        User user = requireLogin();
        FinePayment order = requireOrder(outTradeNo);
        if (!order.getUserId().equals(user.getId())) {
            throw new BusinessException(403, "只能支付本人的缴费单");
        }
        if (!CHANNEL_MOCK.equals(order.getChannel())) {
            throw new BusinessException("该订单为支付宝沙箱缴费单，请通过收银台完成支付");
        }
        if (!"PAID".equals(order.getStatus())) {
            finePaymentMapper.markPaid(outTradeNo, "MOCK" + System.currentTimeMillis());
            log.info("模拟收银台支付成功：outTradeNo={} amount={}", outTradeNo, order.getAmount());
        }
        return finePaymentMapper.findByOutTradeNo(outTradeNo);
    }

    /** 支付宝同步回跳处理：验签（已配置支付宝公钥时）→ 主动查单 → 金额与状态校验 → 置为已支付 */
    @Transactional(rollbackFor = Exception.class)
    public String confirmAlipayReturn(Map<String, String> params) {
        FinePayment order = requireOrder(params == null ? null : params.get("out_trade_no"));
        if ("PAID".equals(order.getStatus())) {
            return order.getOutTradeNo();
        }
        if (!CHANNEL_ALIPAY.equals(order.getChannel())) {
            throw new BusinessException("该缴费单不是支付宝沙箱订单");
        }
        if (alipaySandboxClient.canVerifySign() && !alipaySandboxClient.verifyReturnParams(params)) {
            throw new BusinessException("支付回跳签名校验失败");
        } else if (!alipaySandboxClient.canVerifySign()) {
            log.warn("未配置支付宝公钥，跳过回跳验签，仅以主动查单结果为准：{}", order.getOutTradeNo());
        }
        settleByQuery(order);
        return order.getOutTradeNo();
    }

    /** 支付宝异步通知处理（可选，需要公网可达的 notify_url）：以主动查单结果为准 */
    @Transactional(rollbackFor = Exception.class)
    public String handleAlipayNotify(Map<String, String> params) {
        FinePayment order = requireOrder(params == null ? null : params.get("out_trade_no"));
        if ("PAID".equals(order.getStatus())) {
            return order.getOutTradeNo();
        }
        if (alipaySandboxClient.canVerifySign() && !alipaySandboxClient.verifyReturnParams(params)) {
            throw new BusinessException("异步通知验签失败");
        }
        settleByQuery(order);
        return order.getOutTradeNo();
    }

    public List<FinePayment> listMy() {
        return finePaymentMapper.findByUser(requireLogin().getId());
    }

    public Map<String, Object> financeOverview() {
        return finePaymentMapper.financeOverview();
    }

    private void settleByQuery(FinePayment order) {
        Map<String, Object> query = alipaySandboxClient.queryTrade(order.getOutTradeNo());
        if (!"10000".equals(query.get("code"))) {
            throw new BusinessException("支付结果查询失败：" + query.get("msg"));
        }
        String tradeStatus = String.valueOf(query.get("tradeStatus"));
        if (!"TRADE_SUCCESS".equals(tradeStatus) && !"TRADE_FINISHED".equals(tradeStatus)) {
            throw new BusinessException("订单尚未支付成功，请完成支付后再试");
        }
        try {
            BigDecimal paid = new BigDecimal(String.valueOf(query.get("totalAmount")));
            if (paid.compareTo(order.getAmount()) != 0) {
                throw new BusinessException("支付金额与订单金额不一致，请联系管理员");
            }
        } catch (NumberFormatException e) {
            throw new BusinessException("支付金额格式异常");
        }
        String tradeNo = String.valueOf(query.get("tradeNo"));
        finePaymentMapper.markPaid(order.getOutTradeNo(), tradeNo);
        log.info("支付宝沙箱支付确认成功：outTradeNo={} tradeNo={} amount={}",
                order.getOutTradeNo(), tradeNo, order.getAmount());
    }

    private FinePayment requireOrder(String outTradeNo) {
        if (outTradeNo == null || outTradeNo.trim().isEmpty()) {
            throw new BusinessException("缺少商户订单号");
        }
        FinePayment order = finePaymentMapper.findByOutTradeNo(outTradeNo.trim());
        if (order == null) {
            throw new BusinessException(404, "缴费单不存在");
        }
        return order;
    }

    private User requireLogin() {
        User user = UserContext.get();
        if (user == null) {
            throw new BusinessException(401, "请先登录");
        }
        return user;
    }
}
