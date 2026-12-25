package com.mealwise.module.recommend;

import java.math.BigDecimal;
import java.util.List;

public record RecommendResultVO(
        Long recipeId,
        String recipeName,
        String coverImg,
        Integer cookingTime,
        double coverageRate,
        List<String> coveredFoodNames,
        List<MissingItem> missingItems,
        double score,
        List<String> matchReasonTags,
        String llmSuggestion) {

    public record MissingItem(Long foodId, String foodName, BigDecimal quantity, String unit) {
    }
}
