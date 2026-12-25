package com.mealwise.module.leftover;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record LeftoverDTO(@NotNull @Positive Long recipeId, @NotBlank @Size(max = 256) String description,
                          @Size(max = 64) String quantityDesc, @Pattern(regexp = "fresh|fridge|freeze") String storageType,
                          LocalDate expireDate) {
}
