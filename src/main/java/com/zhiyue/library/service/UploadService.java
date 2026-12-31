package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 图片上传服务：限制扩展名/大小/文件头，按年月分目录存放，返回可访问的 URL。
 */
@Service
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);
    private static final String URL_PREFIX = "/uploads/";
    private static final Set<String> ALLOWED_EXT = Set.of("jpg", "jpeg", "png", "gif", "webp");

    @Value("${app.upload-dir}")
    private String uploadDir;

    @Value("${app.upload-max-size:5242880}")
    private long maxSize;

    public Map<String, Object> uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要上传的图片");
        }
        if (file.getSize() > maxSize) {
            throw new BusinessException("图片大小不能超过 " + (maxSize / 1024 / 1024) + "MB");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0) {
            ext = original.substring(dot + 1).toLowerCase();
        }
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BusinessException("仅支持 jpg / jpeg / png / gif / webp 格式的图片");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.toLowerCase().startsWith("image/")) {
            throw new BusinessException("上传的文件不是图片类型");
        }
        if (!matchesMagic(file, ext)) {
            throw new BusinessException("图片文件内容与扩展名不匹配，请更换图片");
        }

        String month = DateTimeFormatter.ofPattern("yyyyMM").format(LocalDate.now());
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try {
            Path dir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(month);
            Files.createDirectories(dir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(filename), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new BusinessException(500, "图片保存失败，请检查上传目录是否可写");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", "/uploads/" + month + "/" + filename);
        result.put("filename", filename);
        result.put("originalName", original);
        result.put("size", file.getSize());
        return result;
    }

    /**
     * 删除不再使用的封面文件（替换封面、删除图书时调用），避免上传目录孤儿文件堆积。
     * 安全约束：仅接受 /uploads/ 开头的系统路径，归一化后必须仍位于上传目录内；
     * 若当前处于事务中则延迟到事务提交后执行，避免事务回滚后文件已被删除；失败只记告警不影响业务。
     */
    public void deleteByUrlAfterCommit(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(url);
                }
            });
        } else {
            deleteQuietly(url);
        }
    }

    private void deleteQuietly(String url) {
        String relative = url.substring(URL_PREFIX.length());
        if (relative.isEmpty() || relative.contains("..")) {
            return;
        }
        try {
            Path base = Paths.get(uploadDir).toAbsolutePath().normalize();
            Path target = base.resolve(relative).normalize();
            if (!target.startsWith(base) || target.equals(base)) {
                return;
            }
            if (Files.deleteIfExists(target)) {
                log.info("已清理不再使用的封面文件：{}", url);
            }
        } catch (IOException e) {
            log.warn("清理封面文件失败：{}，原因：{}", url, e.getMessage());
        }
    }

    private boolean matchesMagic(MultipartFile file, String ext) {
        byte[] head = new byte[12];
        int read = 0;
        try (InputStream in = file.getInputStream()) {
            // InputStream.read 不保证一次读满，循环读取避免合法 webp 被误判
            while (read < head.length) {
                int n = in.read(head, read, head.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
        } catch (IOException e) {
            return false;
        }
        if (read < 4) {
            return false;
        }
        boolean magicMatches = switch (ext) {
            case "jpg", "jpeg" -> (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
            case "png" -> (head[0] & 0xFF) == 0x89 && head[1] == 0x50 && head[2] == 0x4E && head[3] == 0x47;
            case "gif" -> head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8';
            case "webp" -> read >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                    && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P';
            default -> false;
        };
        if (!magicMatches) {
            return false;
        }
        // JDK ImageIO 支持 jpg/png/gif 的完整解码校验，拦截仅伪造文件头的图片；webp 仅做 RIFF/WEBP 头校验
        if ("webp".equals(ext)) {
            return true;
        }
        try (InputStream in = file.getInputStream()) {
            return ImageIO.read(in) != null;
        } catch (IOException | RuntimeException e) {
            log.warn("图片解码校验失败：{}", e.getMessage());
            return false;
        }
    }
}
