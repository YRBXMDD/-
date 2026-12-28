package com.zhiyue.library.service;

import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.PageUtils;
import com.zhiyue.library.entity.SysLog;
import com.zhiyue.library.mapper.LogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 操作日志服务：异步写入 + 过期日志清理
 */
@Service
public class LogService {

    private static final Logger log = LoggerFactory.getLogger(LogService.class);

    private final LogMapper logMapper;

    @Value("${app.log.retention-days:90}")
    private int retentionDays;

    public LogService(LogMapper logMapper) {
        this.logMapper = logMapper;
    }

    /** 异步写入日志，避免日志落库阻塞业务请求；日志落库失败不影响业务接口返回 */
    @Async("logExecutor")
    public void record(SysLog sysLog) {
        try {
            logMapper.insert(sysLog);
        } catch (Exception e) {
            log.warn("写入操作日志失败：{}", e.getMessage());
        }
    }

    /** 每天凌晨 03:30 清理超过保留天数的历史日志，防止 sys_log 无限增长 */
    @Scheduled(cron = "0 30 3 * * ?")
    public void cleanExpiredLogs() {
        try {
            LocalDate cutoff = LocalDate.now().minusDays(Math.max(retentionDays, 1));
            int deleted = logMapper.deleteBefore(cutoff);
            if (deleted > 0) {
                log.info("操作日志清理：已删除 {} 之前的 {} 条历史日志", cutoff, deleted);
            }
        } catch (Exception e) {
            log.warn("清理历史操作日志失败：{}", e.getMessage());
        }
    }

    public PageResult<SysLog> page(String keyword, Integer success, LocalDate dateFrom, LocalDate dateTo,
                                   Integer page, Integer size) {
        int p = PageUtils.page(page);
        int s = PageUtils.size(size);
        String kw = keyword == null ? null : keyword.trim();
        long total = logMapper.countPage(kw, success, dateFrom, dateTo);
        List<SysLog> list = total == 0 ? List.of()
                : logMapper.findPage(kw, success, dateFrom, dateTo, PageUtils.offset(p, s), s);
        return PageResult.of(total, p, s, list);
    }
}
