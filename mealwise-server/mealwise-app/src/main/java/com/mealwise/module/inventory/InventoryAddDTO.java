package com.mealwise.module.inventory;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InventoryAddDTO(
        @Positive Long foodId,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal quantity,
        @NotBlank @Size(max = 16) String unit,
        @Pattern(regexp = "fresh|fridge|freeze") String storageType,
        LocalDate expireDate,
        LocalDate purchaseDate,
        @PositiveOrZero @Digits(integer = 6, fraction = 2) BigDecimal purchasePrice,
        @Size(max = 256) String note,
        @Size(max = 64) String customName,
        @Size(max = 32768) String photo) {
    public InventoryAddDTO(Long foodId, BigDecimal quantity, String unit, String storageType,
                           LocalDate expireDate, LocalDate purchaseDate, BigDecimal purchasePrice, String note) {
        this(foodId, quantity, unit, storageType, expireDate, purchaseDate, purchasePrice, note, null, null);
    }
}
