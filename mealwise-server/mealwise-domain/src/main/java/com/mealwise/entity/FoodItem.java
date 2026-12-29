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
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer shelfDays;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer fridgeDays;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer freezeDays;
    @TableField(value = "calories_per_100g", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal caloriesPer100g;
    @TableField(value = "protein_per_100g", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal proteinPer100g;
    @TableField(value = "fat_per_100g", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal fatPer100g;
    @TableField(value = "carb_per_100g", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal carbPer100g;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imgUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
