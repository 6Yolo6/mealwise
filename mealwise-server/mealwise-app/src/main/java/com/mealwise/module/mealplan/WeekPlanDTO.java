package com.mealwise.module.mealplan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record WeekPlanDTO(@NotNull LocalDate startDate, @Valid Preferences preferences) {
    public record Preferences(@Positive @Max(20) Integer servings, @Positive @Max(1440) Integer timeBudgetMin,
                              @Positive @Max(1440) Integer timeBudgetWeekend,
                              @Size(max = 20) List<@Size(max = 32) String> flavorTags) {
    }
}
