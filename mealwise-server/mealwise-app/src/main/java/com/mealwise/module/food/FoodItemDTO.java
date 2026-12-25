package com.mealwise.module.food;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record FoodItemDTO(
        @NotBlank @Size(max = 64) String name,
        @Size(max = 30) List<@NotBlank @Size(max = 64) String> aliases,
        @NotBlank @Size(max = 32) String category,
        @NotBlank @Size(max = 16) String unitDefault,
        @Size(max = 16) List<@NotBlank @Size(max = 16) String> unitOptions,
        @Positive Integer shelfDays,
        @Positive Integer fridgeDays,
        @Positive Integer freezeDays,
        @DecimalMin("0") BigDecimal caloriesPer100g,
        @DecimalMin("0") BigDecimal proteinPer100g,
        @DecimalMin("0") BigDecimal fatPer100g,
        @DecimalMin("0") BigDecimal carbPer100g,
        @Size(max = 512) String imgUrl
) {}
