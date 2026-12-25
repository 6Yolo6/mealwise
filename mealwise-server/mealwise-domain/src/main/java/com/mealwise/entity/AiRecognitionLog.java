package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName(value = "ai_recognition_log", autoResultMap = true)
public class AiRecognitionLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String imgUrl;
    private String modelUsed;
    private String rawResponse;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private JsonNode candidates;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private JsonNode confirmed;
    private Integer latencyMs;
    private LocalDateTime createdAt;
}
