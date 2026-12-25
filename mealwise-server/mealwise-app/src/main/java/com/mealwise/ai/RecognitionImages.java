package com.mealwise.ai;

import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.config.MinioConfig;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
@Slf4j
@RequiredArgsConstructor
class RecognitionImages {
    private final MinioClient minio;
    private final MinioConfig.Settings settings;
    private final Clock clock;
    private boolean ready;

    record StoredImage(String key, String uri, String dataUrl) {}

    StoredImage upload(Long userId, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请选择不超过 10 MB 的食材照片");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException failure) {
            throw new BizException(ErrorCode.INVALID_PARAM, "照片无法读取，请重新选择");
        }
        String format = format(bytes);
        String key = LocalDate.now(clock) + "/" + userId + "/" + UUID.randomUUID() + "." + format;
        String bucket = settings.getBucket();
        try {
            ensureBucket(bucket);
            minio.putObject(PutObjectArgs.builder().bucket(bucket).object(key).contentType("image/" + format)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1).build());
        } catch (Exception failure) {
            log.warn("recognition_image_upload_failed userId={} error={}", userId, failure.getClass().getSimpleName());
            throw new BizException(ErrorCode.STORAGE_UNAVAILABLE);
        }
        return new StoredImage(key, "s3://" + bucket + "/" + key,
                "data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(bytes));
    }

    void discard(StoredImage image) {
        try {
            minio.removeObject(RemoveObjectArgs.builder().bucket(settings.getBucket()).object(image.key()).build());
        } catch (Exception failure) {
            log.warn("recognition_image_cleanup_failed key={} error={}", image.key(), failure.getClass().getSimpleName());
        }
    }

    private synchronized void ensureBucket(String bucket) throws Exception {
        if (!ready) {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            ready = true;
        }
    }

    private static String format(byte[] bytes) {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "请选择 JPEG、PNG 或 WebP 格式的图片");
            }
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("png") && !format.equals("webp")) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "仅支持 JPEG、PNG 或 WebP 图片");
                }
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > 25_000_000) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "图片尺寸过大，请先压缩");
                }
                return format;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片无法读取，请重新选择");
        }
    }
}
