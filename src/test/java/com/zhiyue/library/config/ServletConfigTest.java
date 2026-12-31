package com.zhiyue.library.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServletConfigTest {

    @Test
    void systemPropertyOverridesApplicationProperties() {
        String previous = System.getProperty("app.csrf.strict");
        try {
            System.setProperty("app.csrf.strict", "true");
            assertEquals("true", ServletConfig.resolveConfig("app.csrf.strict", "CSRF_STRICT", "false"));
            System.setProperty("app.csrf.strict", "false");
            assertEquals("false", ServletConfig.resolveConfig("app.csrf.strict", "CSRF_STRICT", "false"));
        } finally {
            if (previous == null) {
                System.clearProperty("app.csrf.strict");
            } else {
                System.setProperty("app.csrf.strict", previous);
            }
        }
    }

    @Test
    void readsPlainValueFromApplicationProperties() {
        assertEquals("5242880", ServletConfig.resolveConfig("app.upload-max-size", "UPLOAD_MAX_SIZE", "1"));
    }
}
