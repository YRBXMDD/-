package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.service.MonitorService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 系统运行监控接口（管理员）：基于操作日志统计近 24 小时调用量、成功率、耗时与罚金收入
 */
@RestController
@RequestMapping("/api/monitor")
public class MonitorController {

    private final MonitorService monitorService;

    public MonitorController(MonitorService monitorService) {
        this.monitorService = monitorService;
    }

    @GetMapping("/overview")
    @RequireRole("ADMIN")
    @LogOperation(module = "运行监控", action = "查询运行监控")
    public Result<Map<String, Object>> overview() {
        return Result.ok(monitorService.overview());
    }
}
