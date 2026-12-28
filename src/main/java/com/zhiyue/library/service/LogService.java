package com.zhiyue.library.service;

import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.PageUtils;
import com.zhiyue.library.entity.SysLog;
import com.zhiyue.library.mapper.LogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 操作日志服务
 */
@Service
public class LogService {

    private static final Logger log = LoggerFactory.getLogger(LogService.class);

    private final LogMapper logMapper;

    public LogService(LogMapper logMapper) {
        this.logMapper = logMapper;
    }

    /** 写入日志；日志落库失败不影响业务接口返回 */
    public void record(SysLog sysLog) {
        try {
            logMapper.insert(sysLog);
        } catch (Exception e) {
            log.warn("写入操作日志失败：{}", e.getMessage());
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
