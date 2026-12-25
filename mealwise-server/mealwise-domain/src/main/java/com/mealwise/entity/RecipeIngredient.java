package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

@Data
@TableName(value = "recipe_ingredient", autoResultMap = true)
public class RecipeIngredient {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long recipeId;
    private Long foodId;
    private BigDecimal quantity;
    private String unit;
    private Integer isOptional;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> substituteIds;
    private String note;
    private LocalDateTime createdAt;
}
