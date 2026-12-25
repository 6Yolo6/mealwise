package com.mealwise.module.mealplan;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record MealPlanDTO(@NotNull LocalDate planDate,
                          @NotBlank @Pattern(regexp = "breakfast|lunch|dinner|snack") String mealSlot,
                          @NotNull @Positive Long recipeId, @Positive @Max(20) Integer servings,
                          @Size(max = 256) String note, boolean reuseExisting) {
}
