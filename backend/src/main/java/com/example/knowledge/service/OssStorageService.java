package com.example.knowledge.service;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.ObjectMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class OssStorageService {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final String endpoint;
    private final String bucketName;
    private final String accessKeyId;
    private final String accessKeySecret;

    public OssStorageService(@Value("${app.oss.endpoint}") String endpoint,
                      @Value("${app.oss.bucket-name}") String bucketName,
                      @Value("${app.oss.access-key-id}") String accessKeyId,
                      @Value("${app.oss.access-key-secret}") String accessKeySecret) {
        this.endpoint = endpoint;
        this.bucketName = bucketName;
        this.accessKeyId = accessKeyId;
        this.accessKeySecret = accessKeySecret;
    }

    public String uploadAvatar(Long userId, MultipartFile file) {
        if (file.isEmpty()) throw new IllegalArgumentException("头像文件不能为空");
        String extension = extension(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("头像仅支持 jpg/jpeg/png/webp/gif");
        }

        String objectName = "avatars/" + userId + "/" + LocalDateTime.now().format(FORMATTER)
                + "-" + UUID.randomUUID() + "." + extension;
        OSS oss = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
        try {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(file.getSize());
            if (file.getContentType() != null) metadata.setContentType(file.getContentType());
            oss.putObject(bucketName, objectName, file.getInputStream(), metadata);
            return publicUrl(objectName);
        } catch (Exception ex) {
            throw new IllegalArgumentException("头像上传失败：" + ex.getMessage());
        } finally {
            oss.shutdown();
        }
    }

    private String extension(String fileName) {
        if (fileName == null || !fileName.contains(".")) return "";
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private String publicUrl(String objectName) {
        String cleanEndpoint = endpoint.replace("https://", "").replace("http://", "");
        return "https://" + bucketName + "." + cleanEndpoint + "/" + objectName;
    }
}
