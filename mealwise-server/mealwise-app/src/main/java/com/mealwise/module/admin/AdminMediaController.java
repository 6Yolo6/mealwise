package com.mealwise.module.admin;

import com.mealwise.common.result.R;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class AdminMediaController {
    private final AdminMediaService media;

    @PostMapping(value = "/api/v1/admin/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<AdminMediaService.UploadVO> upload(@RequestPart("file") MultipartFile file) {
        return R.ok(media.upload(file));
    }

    @GetMapping("/api/v1/media/{objectName}")
    public ResponseEntity<byte[]> read(@PathVariable String objectName) {
        var obj = media.fetch(objectName);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic())
                .contentType(MediaType.parseMediaType(obj.contentType()))
                .body(obj.bytes());
    }
}
