package com.zhiyue.library.config;

import com.zhiyue.library.filter.CsrfFilter;
import com.zhiyue.library.filter.SecurityHeadersFilter;
import jakarta.servlet.Filter;
import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRegistration;
import org.springframework.web.filter.CharacterEncodingFilter;
import org.springframework.web.servlet.support.AbstractAnnotationConfigDispatcherServletInitializer;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 替代 web.xml：Tomcat 启动时通过 SPI 自动加载本类，创建根容器与 DispatcherServlet。
 */
public class ServletConfig extends AbstractAnnotationConfigDispatcherServletInitializer {

    private static final long DEFAULT_UPLOAD_MAX_SIZE = 5 * 1024 * 1024L;
    private static final Pattern PLACEHOLDER = Pattern.compile("^\\$\\{([A-Za-z0-9_]+)(?::([^}]*))?}$");

    @Override
    protected Class<?>[] getRootConfigClasses() {
        return new Class<?>[]{AppConfig.class};
    }

    @Override
    protected Class<?>[] getServletConfigClasses() {
        return new Class<?>[]{WebConfig.class};
    }

    @Override
    protected String[] getServletMappings() {
        return new String[]{"/"};
    }

    @Override
    protected Filter[] getServletFilters() {
        // 顺序：安全响应头 → UTF-8 编码 → CSRF 同源校验
        boolean csrfStrict = "true".equalsIgnoreCase(resolveConfig("app.csrf.strict", "CSRF_STRICT", "false"));
        return new Filter[]{new SecurityHeadersFilter(),
                new CharacterEncodingFilter("UTF-8", true),
                new CsrfFilter(csrfStrict)};
    }

    @Override
    public void onStartup(ServletContext servletContext) throws ServletException {
        super.onStartup(servletContext);
        // 会话 Cookie 加 SameSite=Lax，阻断跨站表单/链接携带 JSESSIONID
        servletContext.getSessionCookieConfig().setAttribute("SameSite", "Lax");
        servletContext.getSessionCookieConfig().setHttpOnly(true);
        if ("true".equalsIgnoreCase(resolveConfig("app.session.cookie-secure", "SESSION_COOKIE_SECURE", "false"))) {
            servletContext.getSessionCookieConfig().setSecure(true);
        }
    }

    @Override
    protected void customizeRegistration(ServletRegistration.Dynamic registration) {
        // 文件上传限制与 application.properties 中的 app.upload-max-size 保持同一来源，
        // 支持通过 JVM 参数 -Dapp.upload-max-size=... 覆盖，避免两处配置不一致
        long maxFileSize = resolveUploadMaxSize();
        long maxRequestSize = maxFileSize + 1024 * 1024L;
        registration.setMultipartConfig(new MultipartConfigElement("", maxFileSize, maxRequestSize, 0));
        registration.setLoadOnStartup(1);
    }

    private long resolveUploadMaxSize() {
        String override = System.getProperty("app.upload-max-size");
        if (override != null && !override.isBlank()) {
            try {
                long value = Long.parseLong(override.trim());
                if (value > 0) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // 忽略非法覆盖值，回退配置文件
            }
        }
        try {
            String value = loadApplicationProperties().getProperty("app.upload-max-size");
            if (value != null && !value.isBlank()) {
                return Long.parseLong(value.trim());
            }
        } catch (Exception ignored) {
            // 读取配置失败时使用默认值
        }
        return DEFAULT_UPLOAD_MAX_SIZE;
    }

    /**
     * 读取布尔/字符串配置，优先级：JVM 系统属性（-Dkey=...） > 环境变量 > application.properties > 默认值。
     * 支持 application.properties 中的 ${ENV:default} 占位符写法（如 app.csrf.strict=${CSRF_STRICT:false}），
     * 使 application.properties 中的安全开关真正生效，而不仅仅是 JVM 参数/环境变量。
     */
    static String resolveConfig(String key, String envKey, String defaultValue) {
        String value = System.getProperty(key);
        if (value == null && envKey != null) {
            value = System.getenv(envKey);
        }
        if (value == null) {
            value = loadApplicationProperties().getProperty(key);
        }
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        value = value.trim();
        Matcher matcher = PLACEHOLDER.matcher(value);
        if (matcher.matches()) {
            String env = System.getenv(matcher.group(1));
            if (env != null) {
                return env.trim();
            }
            return matcher.group(2) == null ? defaultValue : matcher.group(2).trim();
        }
        return value;
    }

    private static Properties loadApplicationProperties() {
        Properties properties = new Properties();
        try (InputStream in = ServletConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // 读取失败时按默认值处理
        }
        return properties;
    }
}
