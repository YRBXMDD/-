package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.entity.SysLog;
import com.zhiyue.library.service.LogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * 系统监控 / 操作日志查询接口（仅管理员）
 */
@RestController
@RequestMapping("/api/logs")
@RequireRole("ADMIN")
public class LogController {

    private final LogService logService;

    public LogController(LogService logService) {
        this.logService = logService;
    }

    @GetMapping
    @LogOperation(module = "系统监控", action = "查询操作日志")
    public Result<PageResult<SysLog>> list(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Integer success,
                                           @RequestParam(required = false) String dateFrom,
                                           @RequestParam(required = false) String dateTo,
                                           @RequestParam(required = false) Integer page,
                                           @RequestParam(required = false) Integer size) {
        LocalDate from = parseDate(dateFrom, "开始日期");
        LocalDate to = parseDate(dateTo, "结束日期");
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        return Result.ok(logService.page(keyword, success, from, to, page, size));
    }

    private LocalDate parseDate(String value, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new BusinessException(label + "格式应为 yyyy-MM-dd");
        }
    }
}
