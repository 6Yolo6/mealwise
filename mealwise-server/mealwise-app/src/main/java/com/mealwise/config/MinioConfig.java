package com.mealwise.config;

import io.minio.MinioClient;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioConfig {
    @Bean
    @ConfigurationProperties("minio")
    Settings minioSettings() {
        return new Settings();
    }

    @Bean
    MinioClient minioClient(Settings settings) {
        return MinioClient.builder().endpoint(settings.getEndpoint())
                .credentials(settings.getAccessKey(), settings.getSecretKey()).build();
    }

    @Data
    public static class Settings {
        private String endpoint;
        private String accessKey;
        private String secretKey;
        private String bucket = "ai-recognition";
    }
}
