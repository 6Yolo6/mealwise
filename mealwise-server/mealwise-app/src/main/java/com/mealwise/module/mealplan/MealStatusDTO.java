package com.mealwise.module.mealplan;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record MealStatusDTO(@NotBlank @Pattern(regexp = "cooking|done|skipped") String status,
                            @Size(max = 256) String leftoverDesc, @Size(max = 64) String quantityDesc,
                            @Pattern(regexp = "fresh|fridge|freeze") String storageType, LocalDate expireDate) {
}
