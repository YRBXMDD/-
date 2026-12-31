package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.CategorySaveRequest;
import com.zhiyue.library.entity.Category;
import com.zhiyue.library.service.CategoryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 图书分类接口：查询对所有登录用户开放，增删改仅管理员
 */
@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @LogOperation(module = "分类管理", action = "查询分类列表")
    public Result<List<Category>> list() {
        return Result.ok(categoryService.list());
    }

    @PostMapping
    @RequireRole("ADMIN")
    @LogOperation(module = "分类管理", action = "新增分类")
    public Result<Category> create(@RequestBody CategorySaveRequest req) {
        return Result.ok("分类创建成功", categoryService.create(req));
    }

    @PutMapping("/{id}")
    @RequireRole("ADMIN")
    @LogOperation(module = "分类管理", action = "修改分类")
    public Result<Category> update(@PathVariable Long id, @RequestBody CategorySaveRequest req) {
        return Result.ok("分类已更新", categoryService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequireRole("ADMIN")
    @LogOperation(module = "分类管理", action = "删除分类")
    public Result<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return Result.ok("分类已删除", null);
    }
}
