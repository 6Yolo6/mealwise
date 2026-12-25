package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName(value = "inventory_log")
public class InventoryLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long inventoryId;
    private Long userId;
    private String changeType;
    private BigDecimal delta;
    private BigDecimal quantityAfter;
    private String refType;
    private Long refId;
    private String note;
    private LocalDateTime createdAt;
}
