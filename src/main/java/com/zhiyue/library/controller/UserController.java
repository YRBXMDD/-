package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.UserSaveRequest;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.service.UserService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 用户管理接口（仅管理员）
 */
@RestController
@RequestMapping("/api/users")
@RequireRole("ADMIN")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @LogOperation(module = "用户管理", action = "分页查询用户")
    public Result<PageResult<User>> list(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String role,
                                         @RequestParam(required = false) Integer status,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        return Result.ok(userService.page(keyword, role, status, page, size));
    }

    @PostMapping
    @LogOperation(module = "用户管理", action = "新增用户")
    public Result<User> create(@RequestBody UserSaveRequest req) {
        return Result.ok("用户创建成功", userService.create(req));
    }

    @PutMapping("/{id}")
    @LogOperation(module = "用户管理", action = "修改用户")
    public Result<User> update(@PathVariable Long id, @RequestBody UserSaveRequest req) {
        return Result.ok("用户信息已更新", userService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @LogOperation(module = "用户管理", action = "删除用户")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.ok("用户已删除", null);
    }

    @PutMapping("/{id}/password")
    @LogOperation(module = "用户管理", action = "重置用户密码")
    public Result<Void> resetPassword(@PathVariable Long id, @RequestBody Map<String, String> body) {
        if (body == null) {
            throw new BusinessException("请求内容不能为空");
        }
        userService.resetPassword(id, body.get("password"));
        return Result.ok("密码已重置", null);
    }
}
