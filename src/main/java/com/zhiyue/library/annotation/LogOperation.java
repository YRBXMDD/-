package com.zhiyue.library.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：AOP 切面读取 module / action 写入 sys_log 表。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface LogOperation {

    /** 业务模块，如“图书管理” */
    String module();

    /** 操作名称，如“新增图书” */
    String action();
}
