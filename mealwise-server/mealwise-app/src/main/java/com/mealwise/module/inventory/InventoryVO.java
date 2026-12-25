package com.mealwise.module.inventory;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class InventoryVO {
    private Long id;
    private Long foodId;
    private String foodName;
    private String photo;
    private String category;
    private BigDecimal quantity;
    private String unit;
    private String storageType;
    private LocalDate expireDate;
    private LocalDate purchaseDate;
    private BigDecimal purchasePrice;
    private String note;
    private Integer status;
}
