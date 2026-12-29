package com.zhiyue.library.service;

import com.zhiyue.library.mapper.FinePaymentMapper;
import com.zhiyue.library.mapper.LogMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统运行监控：基于 AOP 操作日志（sys_log）做二次统计，为管理员提供近 24 小时运行画像。
 * 指标：调用量、成功率、平均/最大耗时、逐小时趋势、模块分布、耗时最高操作、罚金收入。
 */
@Service
public class MonitorService {

    private static final DateTimeFormatter HOUR_KEY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH");
    private static final DateTimeFormatter HOUR_LABEL = DateTimeFormatter.ofPattern("HH时");
    private static final DateTimeFormatter GEN_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final LogMapper logMapper;
    private final FinePaymentMapper finePaymentMapper;

    public MonitorService(LogMapper logMapper, FinePaymentMapper finePaymentMapper) {
        this.logMapper = logMapper;
        this.finePaymentMapper = finePaymentMapper;
    }

    public Map<String, Object> overview() {
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime since = end.minusHours(23).withMinute(0).withSecond(0).withNano(0);

        Map<String, Object> raw = logMapper.callOverview(since);
        long calls = num(raw == null ? null : raw.get("total_calls"));
        long failed = num(raw == null ? null : raw.get("failed_calls"));
        long success = Math.max(calls - failed, 0);
        double successRate = calls == 0 ? 100.0 : Math.round(success * 1000.0 / calls) / 10.0;
        double avgMs = dbl(raw == null ? null : raw.get("avg_ms"));
        long maxMs = num(raw == null ? null : raw.get("max_ms"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("calls", calls);
        result.put("success", success);
        result.put("failed", failed);
        result.put("successRate", successRate);
        result.put("avgMs", avgMs);
        result.put("maxMs", maxMs);

        // 逐小时调用趋势（固定 24 个桶，无数据的时段补 0）
        Map<String, Long> hourMap = new LinkedHashMap<>();
        for (Map<String, Object> row : logMapper.hourlyCalls(since)) {
            if (row.get("hour") != null) {
                hourMap.put(String.valueOf(row.get("hour")), num(row.get("cnt")));
            }
        }
        List<Map<String, Object>> hourly = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            LocalDateTime t = since.plusHours(i);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("hour", t.format(HOUR_KEY));
            item.put("label", t.format(HOUR_LABEL));
            item.put("count", hourMap.getOrDefault(t.format(HOUR_KEY), 0L));
            hourly.add(item);
        }
        result.put("hourly", hourly);

        List<Map<String, Object>> modules = new ArrayList<>();
        for (Map<String, Object> row : logMapper.moduleStats(since)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("module", row.get("module"));
            item.put("count", num(row.get("cnt")));
            modules.add(item);
        }
        result.put("modules", modules);

        List<Map<String, Object>> slow = new ArrayList<>();
        for (Map<String, Object> row : logMapper.slowActions(since)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("module", row.get("module"));
            item.put("action", row.get("action"));
            item.put("count", num(row.get("cnt")));
            item.put("avgMs", dbl(row.get("avg_ms")));
            item.put("maxMs", num(row.get("max_ms")));
            slow.add(item);
        }
        result.put("slowActions", slow);

        Map<String, Object> finRaw = finePaymentMapper.financeOverview();
        Map<String, Object> finance = new LinkedHashMap<>();
        finance.put("paidCount", num(finRaw == null ? null : finRaw.get("paid_count")));
        Object amount = finRaw == null ? null : finRaw.get("paid_amount");
        finance.put("paidAmount", amount instanceof BigDecimal bd ? bd : new BigDecimal(String.valueOf(amount == null ? "0" : amount)));
        result.put("finance", finance);
        result.put("generatedAt", LocalDateTime.now().format(GEN_FMT));
        return result;
    }

    private long num(Object v) {
        return v instanceof Number n ? n.longValue() : 0L;
    }

    private double dbl(Object v) {
        return v instanceof Number n ? n.doubleValue() : 0.0;
    }
}
