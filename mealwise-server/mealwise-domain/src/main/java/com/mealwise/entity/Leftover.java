package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName(value = "leftover")
public class Leftover {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long mealPlanId;
    private Long recipeId;
    private String description;
    private String quantityDesc;
    private String storageType;
    private LocalDate expireDate;
    private String status;
    private LocalDateTime consumedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
