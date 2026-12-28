package com.zhiyue.library.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.common.Result;
import com.zhiyue.library.dto.LoginRequest;
import com.zhiyue.library.dto.RegisterRequest;
import com.zhiyue.library.entity.SysLog;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.service.LogService;
import com.zhiyue.library.util.UserContext;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 系统监控切面：拦截所有标注 @LogOperation 的 Controller 方法，
 * 记录操作人、模块、请求地址、参数（密码脱敏）、IP、耗时、执行结果和异常信息。
 */
@Aspect
@Component
public class OperationLogAspect {

    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);
    private static final Pattern PASSWORD_FIELD = Pattern.compile(
            "(\"(?:password|oldPassword|newPassword|confirmPassword|confirmPwd)\"\\s*:\\s*)\"[^\"]*\"");
    private static final int MAX_PARAM_LENGTH = 1000;

    private final LogService logService;
    private final ObjectMapper objectMapper;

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
                && request.getRequestURI().startsWith("/api/logs")) {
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
            sysLog.setIp(clientIp(request));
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
        sysLog.setSuccess(success ? 1 : 0);
        sysLog.setErrorMsg(truncate(errorMsg, 500));
        sysLog.setParams(serializeArgs(args));

        logService.record(sysLog);
    }

    private String serializeArgs(Object[] args) {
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
            String json = objectMapper.writeValueAsString(items);
            json = PASSWORD_FIELD.matcher(json).replaceAll("$1\"******\"");
            return truncate(json, MAX_PARAM_LENGTH);
        } catch (Exception e) {
            return null;
        }
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
