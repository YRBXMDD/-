package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.security.SecureRandom;

/**
 * 注册用轻量算术图形验证码：答案保存在服务端 Session，前端仅拿到图片；
 * 仅当请求携带匹配的测试密钥时才返回题目文本，供自动化回归使用（生产必须置空该密钥）。
 */
@Service
public class CaptchaService {

    public static final String SESSION_CAPTCHA_ANSWER = "CAPTCHA_ANSWER";
    public static final String SESSION_CAPTCHA_EXPIRE = "CAPTCHA_EXPIRE";
    /** 使用密码学安全随机数生成题目，避免 java.util.Random 可预测 */
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long TTL_MILLIS = 5 * 60_000L;

    @Value("${app.captcha.test-key:}")
    private String testKey;

    public Map<String, Object> generate(HttpSession session, String testKeyHeader) {
        int a = 1 + RANDOM.nextInt(9);
        int b = 1 + RANDOM.nextInt(9);
        String question = a + " + " + b + " = ?";
        String answer = String.valueOf(a + b);
        session.setAttribute(SESSION_CAPTCHA_ANSWER, answer);
        session.setAttribute(SESSION_CAPTCHA_EXPIRE, System.currentTimeMillis() + TTL_MILLIS);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("image", "data:image/png;base64," + render(question));
        if (testKey != null && !testKey.isBlank() && testKey.equals(testKeyHeader)) {
            result.put("question", question);
        }
        return result;
    }

    public void verify(HttpSession session, String input) {
        if (session == null) {
            throw new BusinessException("请先获取验证码");
        }
        Object expire = session.getAttribute(SESSION_CAPTCHA_EXPIRE);
        Object answer = session.getAttribute(SESSION_CAPTCHA_ANSWER);
        session.removeAttribute(SESSION_CAPTCHA_ANSWER);
        session.removeAttribute(SESSION_CAPTCHA_EXPIRE);
        if (expire == null || answer == null || (Long) expire < System.currentTimeMillis()) {
            throw new BusinessException("验证码已失效，请点击图片刷新");
        }
        if (input == null || !answer.equals(input.trim())) {
            throw new BusinessException("验证码不正确，请重新输入");
        }
    }

    private String render(String text) {
        int w = 120, h = 40;
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(238, 245, 242));
            g.fillRect(0, 0, w, h);
            for (int i = 0; i < 6; i++) {
                g.setColor(new Color(180 + RANDOM.nextInt(50), 190 + RANDOM.nextInt(50), 180 + RANDOM.nextInt(50)));
                g.drawLine(RANDOM.nextInt(w), RANDOM.nextInt(h), RANDOM.nextInt(w), RANDOM.nextInt(h));
            }
            g.setFont(new Font("SansSerif", Font.BOLD, 20));
            g.setColor(new Color(14, 122, 103));
            g.drawString(text, 10, 28);
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("生成验证码失败", e);
        }
    }
}
