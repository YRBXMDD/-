package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.entity.SysNotify;
import com.zhiyue.library.service.NotifyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 读者消息中心接口 */
@RestController
@RequestMapping("/api/notices")
public class NotifyController {

    private final NotifyService notifyService;

    public NotifyController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @GetMapping("/my")
    @LogOperation(module = "消息中心", action = "查询我的消息")
    public Result<List<SysNotify>> my() {
        return Result.ok(notifyService.listMy());
    }

    @GetMapping("/unread-count")
    @LogOperation(module = "消息中心", action = "查询未读消息数")
    public Result<Map<String, Long>> unreadCount() {
        return Result.ok(Map.of("count", notifyService.unreadCount()));
    }

    @PutMapping("/{id}/read")
    @LogOperation(module = "消息中心", action = "标记消息已读")
    public Result<Void> markRead(@PathVariable Long id) {
        notifyService.markRead(id);
        return Result.ok("已标记为已读", null);
    }

    @PutMapping("/read-all")
    @LogOperation(module = "消息中心", action = "全部标记已读")
    public Result<Void> markAllRead() {
        notifyService.markAllRead();
        return Result.ok("已全部标记为已读", null);
    }
}
