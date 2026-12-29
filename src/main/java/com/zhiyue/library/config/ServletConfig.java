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

/**
 * 替代 web.xml：Tomcat 启动时通过 SPI 自动加载本类，创建根容器与 DispatcherServlet。
 */
public class ServletConfig extends AbstractAnnotationConfigDispatcherServletInitializer {

    private static final long DEFAULT_UPLOAD_MAX_SIZE = 5 * 1024 * 1024L;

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
        return new Filter[]{new SecurityHeadersFilter(), new CharacterEncodingFilter("UTF-8", true), new CsrfFilter()};
    }

    @Override
    public void onStartup(ServletContext servletContext) throws ServletException {
        super.onStartup(servletContext);
        // 会话 Cookie 加 SameSite=Lax，阻断跨站表单/链接携带 JSESSIONID
        servletContext.getSessionCookieConfig().setAttribute("SameSite", "Lax");
        servletContext.getSessionCookieConfig().setHttpOnly(true);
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
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                Properties properties = new Properties();
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                String value = properties.getProperty("app.upload-max-size");
                if (value != null && !value.isBlank()) {
                    return Long.parseLong(value.trim());
                }
            }
        } catch (Exception ignored) {
            // 读取配置失败时使用默认值
        }
        return DEFAULT_UPLOAD_MAX_SIZE;
    }
}
