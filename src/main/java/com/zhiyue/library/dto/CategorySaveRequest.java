package com.zhiyue.library.dto;

import lombok.Data;

/** 图书分类新增 / 修改请求体 */
@Data
public class CategorySaveRequest {

    private String name;
    private String code;
    private String description;
    private Integer sortOrder;
}
