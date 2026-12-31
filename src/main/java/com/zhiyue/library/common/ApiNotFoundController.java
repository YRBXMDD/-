package com.zhiyue.library.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 未匹配的 /api/** 路径兜底：返回统一 JSON 404，避免落到 Tomcat 默认 HTML 页面。
 * Spring 按路径特异性选处理器，已有具体接口优先于本兜底映射。
 */
@RestController
public class ApiNotFoundController {

    @GetMapping("/api/**")
    public Result<Void> notFound() {
        throw new BusinessException(404, "请求的资源不存在");
    }
}
