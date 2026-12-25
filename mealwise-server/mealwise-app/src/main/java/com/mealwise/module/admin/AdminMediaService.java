package com.mealwise.module.admin;

import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class AdminMediaService {
    private static final String BUCKET = "recipe-covers";
    private static final Pattern SAFE_NAME = Pattern.compile("[a-zA-Z0-9._-]{1,128}");
    private final MinioClient minio;
    private boolean bucketReady;

    public record UploadVO(String objectName, String url) {}
    public record MediaObject(byte[] bytes, String contentType) {}

    public UploadVO upload(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请上传不超过 10MB 的图片");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片读取失败");
        }
        String format = detectFormat(bytes);
        String objectName = UUID.randomUUID() + "." + format;
        try {
            ensureBucket();
            minio.putObject(PutObjectArgs.builder()
                    .bucket(BUCKET)
                    .object(objectName)
                    .contentType("image/" + format)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                    .build());
        } catch (Exception e) {
            throw new BizException(ErrorCode.STORAGE_UNAVAILABLE, "图片上传至对象存储失败");
        }
        return new UploadVO(objectName, "/api/v1/media/" + objectName);
    }

    public MediaObject fetch(String objectName) {
        if (objectName == null || !SAFE_NAME.matcher(objectName).matches() || objectName.contains("..")) {
            throw new BizException(ErrorCode.INVALID_PARAM, "非法文件名");
        }
        try {
            var stat = minio.statObject(StatObjectArgs.builder().bucket(BUCKET).object(objectName).build());
            try (var stream = minio.getObject(GetObjectArgs.builder().bucket(BUCKET).object(objectName).build())) {
                String contentType = stat.contentType() != null ? stat.contentType() : "application/octet-stream";
                return new MediaObject(stream.readAllBytes(), contentType);
            }
        } catch (Exception e) {
            throw new BizException(ErrorCode.NOT_FOUND, "图片不存在");
        }
    }

    private synchronized void ensureBucket() throws Exception {
        if (!bucketReady) {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            }
            bucketReady = true;
        }
    }

    private static String detectFormat(byte[] bytes) {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "仅支持 JPEG、PNG 或 WebP 图片");
            }
            var reader = readers.next();
            try {
                String fmt = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!fmt.equals("jpeg") && !fmt.equals("png") && !fmt.equals("webp")) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "仅支持 JPEG、PNG 或 WebP 图片");
                }
                return fmt;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new BizException(ErrorCode.INVALID_PARAM, "无法解析图片内容");
        }
    }
}
