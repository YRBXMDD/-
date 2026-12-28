package com.zhiyue.library.dto;

import lombok.Data;

@Data
public class ProfileUpdateRequest {

    private String realName;
    private String phone;
    private String email;
}
