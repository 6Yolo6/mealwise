package com.mealwise.module.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface NutritionService {
    record DailyNutrition(
            LocalDate date,
            BigDecimal calories,
            BigDecimal protein,
            BigDecimal fat,
            BigDecimal carb,
            int mealsCount
    ) {}

    record MacroRatio(
            BigDecimal proteinPct,
            BigDecimal fatPct,
            BigDecimal carbPct
    ) {}

    record WeeklyNutritionVO(
            LocalDate startDate,
            LocalDate endDate,
            List<DailyNutrition> daily,
            BigDecimal totalCalories,
            BigDecimal avgDailyCalories,
            BigDecimal totalProtein,
            BigDecimal totalFat,
            BigDecimal totalCarb,
            int totalMeals,
            MacroRatio macroRatio
    ) {}

    WeeklyNutritionVO weekly(Long userId, LocalDate endDate);
}
