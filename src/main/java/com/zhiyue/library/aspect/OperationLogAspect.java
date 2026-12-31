package com.zhiyue.library.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.LoginRequest;
import com.zhiyue.library.dto.RegisterRequest;
import com.zhiyue.library.entity.SysLog;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.service.LogService;
import com.zhiyue.library.util.UserContext;
import com.zhiyue.library.util.WebUtils;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 系统监控切面：拦截所有标注 @LogOperation 的 Controller 方法，
 * 记录操作人、模块、请求地址、参数（密码脱敏）、IP、耗时、执行结果和异常信息。
 */
@Aspect
@Component
public class OperationLogAspect {

    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);
    /** 日志参数中需要脱敏的字段名（按 JSON 字段做值替换，不再对序列化后的文本做正则替换） */
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password", "oldPassword", "newPassword", "confirmPassword", "confirmPwd", "phone", "email", "captcha");
    private static final int MAX_PARAM_LENGTH = 1000;

    private final LogService logService;
    private final ObjectMapper objectMapper;

    /** 成功的 GET 请求采样率（1.0=全量记录，0.1=只记录 10%），失败请求始终记录 */
    @Value("${app.log.sample-get-rate:1.0}")
    private double getSampleRate = 1.0;

    public OperationLogAspect(LogService logService, ObjectMapper objectMapper) {
        this.logService = logService;
        this.objectMapper = objectMapper;
    }

    @Around("execution(public * com.zhiyue.library.controller..*(..)) && @annotation(logOperation)")
    public Object around(ProceedingJoinPoint pjp, LogOperation logOperation) throws Throwable {
        long start = System.currentTimeMillis();
        Object result = null;
        Throwable error = null;
        try {
            result = pjp.proceed();
            return result;
        } catch (Throwable t) {
            error = t;
            throw t;
        } finally {
            try {
                recordLog(pjp, logOperation, result, error, System.currentTimeMillis() - start);
            } catch (Exception e) {
                log.warn("AOP 记录操作日志异常：{}", e.getMessage());
            }
        }
    }

    private void recordLog(ProceedingJoinPoint pjp, LogOperation annotation, Object result,
                           Throwable error, long durationMs) {
        HttpServletRequest request = currentRequest();
        if (request != null && "GET".equalsIgnoreCase(request.getMethod())
                && WebUtils.pathWithinApp(request).startsWith("/api/logs")) {
            // 查询日志本身不再产生日志，避免列表被查询动作刷屏
            return;
        }

        SysLog sysLog = new SysLog();
        sysLog.setModule(annotation.module());
        sysLog.setAction(annotation.action());
        sysLog.setMethod(pjp.getSignature().getDeclaringTypeName() + "." + pjp.getSignature().getName());
        if (request != null) {
            sysLog.setRequestUri(request.getRequestURI());
            sysLog.setHttpMethod(request.getMethod());
            sysLog.setIp(WebUtils.clientIp(request));
        }
        sysLog.setDurationMs(durationMs);

        User loginUser = UserContext.get();
        if (loginUser != null) {
            sysLog.setUserId(loginUser.getId());
            sysLog.setUsername(loginUser.getUsername());
        }

        Object[] args = pjp.getArgs();
        // 登录 / 注册时 UserContext 还没有值，从请求参数或返回结果中取用户名
        if (sysLog.getUsername() == null) {
            for (Object arg : args) {
                if (arg instanceof LoginRequest lr && lr.getUsername() != null) {
                    sysLog.setUsername(lr.getUsername().trim());
                } else if (arg instanceof RegisterRequest rr && rr.getUsername() != null) {
                    sysLog.setUsername(rr.getUsername().trim());
                }
            }
        }
        if (sysLog.getUsername() == null && result instanceof Result<?> r && r.getData() instanceof User u) {
            sysLog.setUsername(u.getUsername());
            sysLog.setUserId(u.getId());
        }

        boolean success = error == null;
        String errorMsg = null;
        if (error != null) {
            errorMsg = error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName();
        } else if (result instanceof Result<?> r && r.getCode() != 200) {
            success = false;
            errorMsg = r.getMessage();
        }
        // GET 成功请求可按比例采样，降低高频查询的日志写入量；失败请求始终留痕
        if (success && request != null && "GET".equalsIgnoreCase(request.getMethod())
                && getSampleRate < 1.0 && Math.random() >= getSampleRate) {
            return;
        }
        sysLog.setSuccess(success ? 1 : 0);
        sysLog.setErrorMsg(truncate(errorMsg, 500));
        sysLog.setParams(serializeArgs(args));

        logService.record(sysLog);
    }

    /** 包级可见，便于单元测试直接验证脱敏结果 */
    String serializeArgs(Object[] args) {
        List<Object> items = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null) {
                items.add(null);
            } else if (arg instanceof ServletRequest || arg instanceof ServletResponse || arg instanceof HttpSession
                    || arg instanceof BindingResult) {
                continue;
            } else if (arg instanceof MultipartFile file) {
                Map<String, Object> info = new LinkedHashMap<>();
                info.put("originalFilename", file.getOriginalFilename());
                info.put("size", file.getSize());
                items.add(info);
            } else {
                items.add(arg);
            }
        }
        try {
            JsonNode tree = objectMapper.valueToTree(items);
            maskSensitiveFields(tree);
            return truncate(objectMapper.writeValueAsString(tree), MAX_PARAM_LENGTH);
        } catch (Exception e) {
            return null;
        }
    }

    /** 字段级脱敏：按字段名把值替换为 ******，密码含引号/转义字符时也不会残留片段 */
    private void maskSensitiveFields(JsonNode node) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            ObjectNode object = (ObjectNode) node;
            List<String> names = new ArrayList<>();
            object.fieldNames().forEachRemaining(names::add);
            for (String name : names) {
                JsonNode value = object.get(name);
                if (SENSITIVE_FIELDS.contains(name)) {
                    if (value != null && !value.isNull() && value.isValueNode()) {
                        object.put(name, "******");
                    }
                } else {
                    maskSensitiveFields(value);
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                maskSensitiveFields(child);
            }
        }
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
