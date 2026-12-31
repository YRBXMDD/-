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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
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
    private final TransactionTemplate txTemplate;

    /** 模拟收银台仅用于本地演示；配置支付宝沙箱后自动禁用，生产必须设为 false */
    @Value("${app.fines.mock-enabled:false}")
    private boolean mockEnabled;

    public FinePaymentService(FinePaymentMapper finePaymentMapper, BorrowMapper borrowMapper,
                              AlipaySandboxClient alipaySandboxClient, PlatformTransactionManager txManager) {
        this.finePaymentMapper = finePaymentMapper;
        this.borrowMapper = borrowMapper;
        this.alipaySandboxClient = alipaySandboxClient;
        this.txTemplate = new TransactionTemplate(txManager);
    }

    /** 为本人某条已归还且有罚金的借阅记录创建（或复用）待支付缴费单 */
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
        if (existing != null && "UNPAID".equals(existing.getStatus()) && CHANNEL_ALIPAY.equals(existing.getChannel())) {
            // 支付可能已完成但浏览器未回跳；主动查单必须在事务外执行，避免长时间占用数据库连接
            trySyncPaid(existing);
            existing = finePaymentMapper.findLatestByRecord(recordId);
            if (existing != null && "PAID".equals(existing.getStatus())) {
                throw new BusinessException("该笔罚金已结清，请刷新页面查看");
            }
        }

        // 短事务内锁定借阅记录行，串行化同一记录的并发下单，避免生成多笔待支付单
        FinePayment order = txTemplate.execute(status -> {
            if (borrowMapper.findByIdForUpdate(recordId) == null) {
                throw new BusinessException(404, "借阅记录不存在");
            }
            if (finePaymentMapper.findPaidByRecord(recordId) != null) {
                throw new BusinessException("该笔罚金已结清，无需重复缴纳");
            }
            FinePayment latest = finePaymentMapper.findLatestByRecord(recordId);
            if (latest != null && "UNPAID".equals(latest.getStatus())) {
                if (CHANNEL_MOCK.equals(latest.getChannel()) && !mockAllowance()) {
                    throw new BusinessException("模拟收银台已禁用，请联系管理员配置在线支付");
                }
                return latest;
            }
            String channel = resolveChannel();
            FinePayment created = new FinePayment();
            created.setBorrowRecordId(recordId);
            created.setUserId(user.getId());
            created.setOutTradeNo("FP" + recordId + System.currentTimeMillis()
                    + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
            created.setAmount(fine.setScale(2, RoundingMode.HALF_UP));
            created.setChannel(channel);
            created.setStatus("UNPAID");
            finePaymentMapper.insert(created);
            return created;
        });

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
        if (!mockAllowance()) {
            throw new BusinessException(403, "模拟收银台已禁用，请使用在线支付完成缴费");
        }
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

    /** 支付宝同步回跳处理：强制验签 → 主动查单 → 金额与状态校验 → 置为已支付 */
    public String confirmAlipayReturn(Map<String, String> params) {
        FinePayment order = requireOrder(params == null ? null : params.get("out_trade_no"));
        if ("PAID".equals(order.getStatus())) {
            return order.getOutTradeNo();
        }
        if (!CHANNEL_ALIPAY.equals(order.getChannel())) {
            throw new BusinessException("该缴费单不是支付宝沙箱订单");
        }
        if (!alipaySandboxClient.canVerifySign()
                || !alipaySandboxClient.verifyReturnParams(params, order.getAmount())) {
            throw new BusinessException("支付回跳签名或金额校验失败");
        }
        settleByQuery(order);
        return order.getOutTradeNo();
    }

    /** 支付宝异步通知处理（可选，需要公网可达的 notify_url）：强制验签 + 主动查单 */
    public String handleAlipayNotify(Map<String, String> params) {
        FinePayment order = requireOrder(params == null ? null : params.get("out_trade_no"));
        if ("PAID".equals(order.getStatus())) {
            return order.getOutTradeNo();
        }
        if (!CHANNEL_ALIPAY.equals(order.getChannel())) {
            throw new BusinessException("该缴费单不是支付宝沙箱订单");
        }
        if (!alipaySandboxClient.canVerifySign()
                || !alipaySandboxClient.verifyReturnParams(params, order.getAmount())) {
            throw new BusinessException("异步通知验签或金额校验失败");
        }
        settleByQuery(order);
        return order.getOutTradeNo();
    }

    /**
     * 我的缴费记录：对仍处于待支付的支付宝订单做一次主动查单补偿。
     * 解决"支付宝已付款但同步回跳未到达（用户关掉收银台标签页、手机关闭、弱网）导致页面状态不刷新"的问题。
     */
    public List<FinePayment> listMy() {
        Long userId = requireLogin().getId();
        LocalDateTime since = LocalDateTime.now().minusHours(24);
        List<FinePayment> list = finePaymentMapper.findByUser(userId);
        boolean changed = false;
        int checked = 0;
        for (FinePayment p : list) {
            // 单次请求最多查 3 笔，避免外部接口超时叠加拖慢页面
            if (checked >= 3) {
                break;
            }
            if (p.getStatus() != null && "UNPAID".equals(p.getStatus()) && CHANNEL_ALIPAY.equals(p.getChannel())
                    && p.getCreatedAt() != null && p.getCreatedAt().isAfter(since)) {
                checked++;
                if (trySyncPaid(p)) {
                    changed = true;
                }
            }
        }
        return changed ? finePaymentMapper.findByUser(userId) : list;
    }

    /**
     * 定时对账补偿：每 2 分钟扫描近 24 小时仍待支付的支付宝沙箱订单并主动查单，
     * 即使前端从未回跳/刷新，已付款订单也会在后台被正确置为已支付
     */
    @Scheduled(initialDelay = 30_000, fixedDelay = 120_000)
    public void reconcilePendingPayments() {
        try {
            List<FinePayment> pending = finePaymentMapper.findPendingAlipay(LocalDateTime.now().minusHours(24), 20);
            for (FinePayment p : pending) {
                trySyncPaid(p);
            }
        } catch (Exception e) {
            log.warn("定时对账扫描失败：{}", e.getMessage());
        }
    }

    /**
     * 主动查单：订单已支付（TRADE_SUCCESS / TRADE_FINISHED）且金额一致时置为 PAID。
     * 查不到交易（ACQ.TRADE_NOT_EXIST）或网络异常时保持原状态，不影响业务返回。
     */
    private boolean trySyncPaid(FinePayment order) {
        if (order == null || !"UNPAID".equals(order.getStatus()) || !CHANNEL_ALIPAY.equals(order.getChannel())) {
            return false;
        }
        try {
            Map<String, Object> query = alipaySandboxClient.queryTrade(order.getOutTradeNo());
            if (!"10000".equals(query.get("code"))) {
                return false;
            }
            String tradeStatus = String.valueOf(query.get("tradeStatus"));
            if (!"TRADE_SUCCESS".equals(tradeStatus) && !"TRADE_FINISHED".equals(tradeStatus)) {
                return false;
            }
            if (!order.getOutTradeNo().equals(String.valueOf(query.get("outTradeNo")))) {
                log.warn("对账订单号不匹配，忽略自动确认：expected={} actual={}",
                        order.getOutTradeNo(), query.get("outTradeNo"));
                return false;
            }
            BigDecimal paid = new BigDecimal(String.valueOf(query.get("totalAmount")));
            if (paid.compareTo(order.getAmount()) != 0) {
                log.warn("对账金额不一致，忽略自动确认：outTradeNo={} orderAmount={} paid={}",
                        order.getOutTradeNo(), order.getAmount(), paid);
                return false;
            }
            String tradeNo = String.valueOf(query.get("tradeNo"));
            int updated = finePaymentMapper.markPaid(order.getOutTradeNo(), tradeNo);
            if (updated > 0) {
                log.info("主动查单确认支付成功：outTradeNo={} tradeNo={} amount={}",
                        order.getOutTradeNo(), tradeNo, order.getAmount());
                return true;
            }
        } catch (Exception e) {
            log.warn("主动查单失败（保持待支付，稍后重试）：outTradeNo={} 原因：{}", order.getOutTradeNo(), e.getMessage());
        }
        return false;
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
        if (!order.getOutTradeNo().equals(String.valueOf(query.get("outTradeNo")))) {
            throw new BusinessException("支付查询结果与订单号不匹配");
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

    /** 仅本地演示且未配置支付宝沙箱时允许模拟收银台 */
    private boolean mockAllowance() {
        return mockEnabled && !alipaySandboxClient.isConfigured();
    }

    private String resolveChannel() {
        if (alipaySandboxClient.isConfigured()) {
            return CHANNEL_ALIPAY;
        }
        if (mockEnabled) {
            return CHANNEL_MOCK;
        }
        throw new BusinessException("在线支付尚未配置，暂不支持罚金缴纳");
    }

    private User requireLogin() {
        User user = UserContext.get();
        if (user == null) {
            throw new BusinessException(401, "请先登录");
        }
        return user;
    }
}
