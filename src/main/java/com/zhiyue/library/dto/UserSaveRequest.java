package com.zhiyue.library.dto;

import lombok.Data;

@Data
public class UserSaveRequest {

    private String username;
    private String password;
    private String realName;
    private String phone;
    private String email;
    /** ADMIN / READER */
    private String role;
    /** 1-启用，0-禁用 */
    private Integer status;
}
