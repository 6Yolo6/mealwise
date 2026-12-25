package com.mealwise.module.recipe;

import java.math.BigDecimal;
import java.util.List;

public record RecipeIngredientVO(Long id, Long foodId, String foodName, String category,
                                 BigDecimal quantity, String unit, Integer isOptional,
                                 List<Long> substituteIds, String note, BigDecimal available, BigDecimal missingQuantity) {
}
