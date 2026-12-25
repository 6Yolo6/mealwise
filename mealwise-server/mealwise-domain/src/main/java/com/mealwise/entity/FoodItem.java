package com.mealwise.entity;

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
@TableName(value = "food_item", autoResultMap = true)
public class FoodItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> aliases;
    private String category;
    private String unitDefault;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> unitOptions;
    private Integer shelfDays;
    private Integer fridgeDays;
    private Integer freezeDays;
    @TableField("calories_per_100g")
    private BigDecimal caloriesPer100g;
    @TableField("protein_per_100g")
    private BigDecimal proteinPer100g;
    @TableField("fat_per_100g")
    private BigDecimal fatPer100g;
    @TableField("carb_per_100g")
    private BigDecimal carbPer100g;
    private String imgUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
