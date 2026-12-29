package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

@Data
@TableName(value = "recipe", autoResultMap = true)
public class Recipe {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    private String cuisineType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String mealType;
    private Integer cookingTime;
    private Integer difficulty;
    private Integer servings;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> tags;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> applianceRequired;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String coverImg;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal calorieTotal;
    private String source;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
