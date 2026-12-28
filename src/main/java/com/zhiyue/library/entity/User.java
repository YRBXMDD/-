package com.zhiyue.library.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统用户（读者 / 管理员）
 */
@Data
public class User {

    private Long id;
    private String username;

    /** BCrypt 密文，禁止序列化到前端 */
    @JsonIgnore
    private String password;

    private String realName;
    private String phone;
    private String email;

    /** ADMIN-管理员，READER-读者 */
    private String role;

    /** 1-启用，0-禁用 */
    private Integer status;

    private String avatar;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
