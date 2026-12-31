package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.BookSaveRequest;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.service.BookService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 图书接口：多条件分页查询 / 详情对所有登录用户开放；增删改仅管理员
 */
@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    @LogOperation(module = "图书管理", action = "多条件分页查询图书")
    public Result<PageResult<Book>> list(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Long categoryId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) Boolean availableOnly,
                                         @RequestParam(required = false) String sort,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        return Result.ok(bookService.page(keyword, categoryId, status, availableOnly, sort, page, size));
    }

    @GetMapping("/hot")
    @LogOperation(module = "图书管理", action = "查询热门图书")
    public Result<List<Book>> hot(@RequestParam(required = false, defaultValue = "5") Integer limit) {
        return Result.ok(bookService.hot(limit));
    }

    @GetMapping("/{id}")
    @LogOperation(module = "图书管理", action = "查询图书详情")
    public Result<Book> detail(@PathVariable Long id) {
        return Result.ok(bookService.getById(id));
    }

    @PostMapping
    @RequireRole("ADMIN")
    @LogOperation(module = "图书管理", action = "新增图书")
    public Result<Book> create(@RequestBody BookSaveRequest req) {
        return Result.ok("图书新增成功", bookService.create(req));
    }

    @PutMapping("/{id}")
    @RequireRole("ADMIN")
    @LogOperation(module = "图书管理", action = "修改图书")
    public Result<Book> update(@PathVariable Long id, @RequestBody BookSaveRequest req) {
        return Result.ok("图书信息已更新", bookService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequireRole("ADMIN")
    @LogOperation(module = "图书管理", action = "删除图书")
    public Result<Void> delete(@PathVariable Long id) {
        bookService.delete(id);
        return Result.ok("图书已删除", null);
    }
}
