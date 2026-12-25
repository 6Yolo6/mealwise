package com.mealwise.module.analytics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NutritionServiceImpl implements NutritionService {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Map<String, BigDecimal> PIECE_GRAMS = Map.ofEntries(
            Map.entry("鸡蛋", BigDecimal.valueOf(55)),
            Map.entry("西红柿", BigDecimal.valueOf(150)),
            Map.entry("土豆", BigDecimal.valueOf(180)),
            Map.entry("青椒", BigDecimal.valueOf(80)),
            Map.entry("洋葱", BigDecimal.valueOf(150)),
            Map.entry("苹果", BigDecimal.valueOf(180)),
            Map.entry("橙子", BigDecimal.valueOf(160)),
            Map.entry("红薯", BigDecimal.valueOf(200)),
            Map.entry("南瓜", BigDecimal.valueOf(500))
    );

    private final AnalyticsMapper analytics;
    private final Clock clock;

    private static final class DayBucket {
        BigDecimal calories = BigDecimal.ZERO;
        BigDecimal protein = BigDecimal.ZERO;
        BigDecimal fat = BigDecimal.ZERO;
        BigDecimal carb = BigDecimal.ZERO;
        int mealsCount = 0;
    }

    @Override
    public WeeklyNutritionVO weekly(Long userId, LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now(clock) : endDate;
        LocalDate start = end.minusDays(6);
        Map<LocalDate, DayBucket> byDay = new LinkedHashMap<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            byDay.put(day, new DayBucket());
        }
        var rows = analytics.completedMealNutrition(userId, start, end);
        Map<Long, List<AnalyticsMapper.MealNutritionRow>> byMeal = new LinkedHashMap<>();
        for (var row : rows) {
            byMeal.computeIfAbsent(row.mealPlanId(), key -> new ArrayList<>()).add(row);
        }
        for (var mealRows : byMeal.values()) {
            var first = mealRows.getFirst();
            DayBucket bucket = byDay.get(first.planDate());
            if (bucket == null) {
                continue;
            }
            bucket.mealsCount++;
            BigDecimal ratio = BigDecimal.valueOf(Math.max(1, Objects.requireNonNullElse(first.planServings(), 1)))
                    .divide(BigDecimal.valueOf(Math.max(1, Objects.requireNonNullElse(first.recipeServings(), 1))), 4, RoundingMode.HALF_UP);
            BigDecimal mealCal = BigDecimal.ZERO;
            BigDecimal mealPro = BigDecimal.ZERO;
            BigDecimal mealFat = BigDecimal.ZERO;
            BigDecimal mealCarb = BigDecimal.ZERO;
            for (var row : mealRows) {
                if (row.ingredientQty() == null || row.ingredientUnit() == null) {
                    continue;
                }
                BigDecimal grams = toGrams(row.foodName(), row.ingredientQty(), row.ingredientUnit()).multiply(ratio);
                BigDecimal factor = grams.divide(HUNDRED, 4, RoundingMode.HALF_UP);
                if (row.caloriesPer100g() != null) {
                    mealCal = mealCal.add(row.caloriesPer100g().multiply(factor));
                }
                if (row.proteinPer100g() != null) {
                    mealPro = mealPro.add(row.proteinPer100g().multiply(factor));
                }
                if (row.fatPer100g() != null) {
                    mealFat = mealFat.add(row.fatPer100g().multiply(factor));
                }
                if (row.carbPer100g() != null) {
                    mealCarb = mealCarb.add(row.carbPer100g().multiply(factor));
                }
            }
            if (mealCal.signum() == 0 && first.recipeCalorieTotal() != null) {
                mealCal = first.recipeCalorieTotal().multiply(ratio);
            }
            bucket.calories = bucket.calories.add(mealCal);
            bucket.protein = bucket.protein.add(mealPro);
            bucket.fat = bucket.fat.add(mealFat);
            bucket.carb = bucket.carb.add(mealCarb);
        }

        List<DailyNutrition> daily = new ArrayList<>(7);
        BigDecimal totalCal = BigDecimal.ZERO;
        BigDecimal totalPro = BigDecimal.ZERO;
        BigDecimal totalFat = BigDecimal.ZERO;
        BigDecimal totalCarb = BigDecimal.ZERO;
        int totalMeals = 0;
        for (var entry : byDay.entrySet()) {
            DayBucket b = entry.getValue();
            BigDecimal cal = round1(b.calories);
            BigDecimal pro = round1(b.protein);
            BigDecimal fat = round1(b.fat);
            BigDecimal carb = round1(b.carb);
            daily.add(new DailyNutrition(entry.getKey(), cal, pro, fat, carb, b.mealsCount));
            totalCal = totalCal.add(cal);
            totalPro = totalPro.add(pro);
            totalFat = totalFat.add(fat);
            totalCarb = totalCarb.add(carb);
            totalMeals += b.mealsCount;
        }
        BigDecimal avgCal = totalCal.divide(BigDecimal.valueOf(7), 1, RoundingMode.HALF_UP);
        BigDecimal proKcal = totalPro.multiply(BigDecimal.valueOf(4));
        BigDecimal fatKcal = totalFat.multiply(BigDecimal.valueOf(9));
        BigDecimal carbKcal = totalCarb.multiply(BigDecimal.valueOf(4));
        BigDecimal macroSum = proKcal.add(fatKcal).add(carbKcal);
        MacroRatio macroRatio;
        if (macroSum.signum() > 0) {
            BigDecimal proPct = proKcal.multiply(HUNDRED).divide(macroSum, 1, RoundingMode.HALF_UP);
            BigDecimal fatPct = fatKcal.multiply(HUNDRED).divide(macroSum, 1, RoundingMode.HALF_UP);
            BigDecimal carbPct = HUNDRED.subtract(proPct).subtract(fatPct).max(BigDecimal.ZERO);
            macroRatio = new MacroRatio(proPct, fatPct, carbPct);
        } else {
            macroRatio = new MacroRatio(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        return new WeeklyNutritionVO(start, end, daily, round1(totalCal), avgCal,
                round1(totalPro), round1(totalFat), round1(totalCarb), totalMeals, macroRatio);
    }

    static BigDecimal toGrams(String foodName, BigDecimal qty, String unit) {
        if (qty == null || unit == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal factor = switch (unit.strip()) {
            case "克", "g", "毫升", "ml" -> BigDecimal.ONE;
            case "斤" -> BigDecimal.valueOf(500);
            case "公斤", "千克", "kg", "升", "L" -> BigDecimal.valueOf(1000);
            case "个" -> PIECE_GRAMS.getOrDefault(foodName, BigDecimal.valueOf(100));
            case "根" -> BigDecimal.valueOf(150);
            case "块" -> BigDecimal.valueOf(180);
            case "颗" -> BigDecimal.valueOf(200);
            case "把" -> BigDecimal.valueOf(100);
            case "片" -> BigDecimal.valueOf(35);
            case "只" -> BigDecimal.valueOf(30);
            case "盒", "瓶", "袋" -> BigDecimal.valueOf(250);
            case "头" -> BigDecimal.valueOf(50);
            default -> BigDecimal.valueOf(100);
        };
        return qty.multiply(factor);
    }

    private static BigDecimal round1(BigDecimal value) {
        return value.setScale(1, RoundingMode.HALF_UP);
    }
}
