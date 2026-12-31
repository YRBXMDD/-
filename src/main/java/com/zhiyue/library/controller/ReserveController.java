package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.BorrowRequest;
import com.zhiyue.library.entity.BookReserve;
import com.zhiyue.library.service.ReserveService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 图书预约接口 */
@RestController
@RequestMapping("/api/reserves")
public class ReserveController {

    private final ReserveService reserveService;

    public ReserveController(ReserveService reserveService) {
        this.reserveService = reserveService;
    }

    @PostMapping
    @LogOperation(module = "预约管理", action = "预约图书")
    public Result<BookReserve> create(@RequestBody BorrowRequest req) {
        return Result.ok("预约成功，到书后将通知您", reserveService.create(req == null ? null : req.getBookId()));
    }

    @GetMapping("/my")
    @LogOperation(module = "预约管理", action = "查询我的预约")
    public Result<List<BookReserve>> my() {
        return Result.ok(reserveService.listMy());
    }

    @GetMapping
    @RequireRole("ADMIN")
    @LogOperation(module = "预约管理", action = "查询全部预约")
    public Result<List<BookReserve>> all() {
        return Result.ok(reserveService.listAll());
    }

    @DeleteMapping("/{id}")
    @LogOperation(module = "预约管理", action = "取消预约")
    public Result<Void> cancel(@PathVariable Long id) {
        reserveService.cancel(id);
        return Result.ok("预约已取消", null);
    }
}
