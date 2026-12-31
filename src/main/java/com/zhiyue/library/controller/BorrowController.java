package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.BorrowRequest;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.service.BorrowService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 借阅接口：借书 / 还书 / 续借 / 我的借阅 / 全部借阅（管理员）
 */
@RestController
@RequestMapping("/api/borrows")
public class BorrowController {

    private final BorrowService borrowService;

    public BorrowController(BorrowService borrowService) {
        this.borrowService = borrowService;
    }

    @PostMapping
    @LogOperation(module = "借阅管理", action = "借阅图书")
    public Result<BorrowRecord> borrow(@RequestBody BorrowRequest req) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        return Result.ok("借阅成功", borrowService.borrow(req.getBookId()));
    }

    @PostMapping("/{id}/return")
    @LogOperation(module = "借阅管理", action = "归还图书")
    public Result<BorrowRecord> returnBook(@PathVariable Long id) {
        return Result.ok("归还成功", borrowService.returnBook(id));
    }

    @PostMapping("/{id}/renew")
    @LogOperation(module = "借阅管理", action = "续借图书")
    public Result<BorrowRecord> renew(@PathVariable Long id) {
        return Result.ok("续借成功", borrowService.renew(id));
    }

    @GetMapping("/my")
    @LogOperation(module = "借阅管理", action = "查询我的借阅")
    public Result<PageResult<BorrowRecord>> my(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return Result.ok(borrowService.pageMy(keyword, status, page, size));
    }

    @GetMapping
    @RequireRole("ADMIN")
    @LogOperation(module = "借阅管理", action = "查询全部借阅记录")
    public Result<PageResult<BorrowRecord>> list(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return Result.ok(borrowService.pageAll(keyword, status, page, size));
    }
}
