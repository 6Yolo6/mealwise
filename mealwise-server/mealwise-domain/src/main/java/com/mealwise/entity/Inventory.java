package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName(value = "inventory")
public class Inventory {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long foodId;
    private String customName;
    private String photo;
    private BigDecimal quantity;
    private String unit;
    private String storageType;
    private LocalDate expireDate;
    private LocalDate purchaseDate;
    private BigDecimal purchasePrice;
    private String note;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
