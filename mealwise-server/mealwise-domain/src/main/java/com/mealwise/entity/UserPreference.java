package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

@Data
@TableName(value = "user_preference", autoResultMap = true)
public class UserPreference {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Integer spicyLevel;
    private String dietType;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> allergyIds;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> dislikeIds;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> flavorTags;
    private Integer timeBudgetMin;
    private Integer timeBudgetWeekend;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
