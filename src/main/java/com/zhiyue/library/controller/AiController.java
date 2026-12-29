package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.service.AiAssistantService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * AI 图书助手接口：自然语言咨询馆藏、推荐图书（大模型不可用时自动降级为本地馆藏检索）
 */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiAssistantService aiAssistantService;

    public AiController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @PostMapping("/chat")
    @LogOperation(module = "AI 助手", action = "智能问答")
    public Result<Map<String, Object>> chat(@RequestBody Map<String, String> body) {
        String message = body == null ? null : body.get("message");
        return Result.ok(aiAssistantService.chat(message));
    }
}
