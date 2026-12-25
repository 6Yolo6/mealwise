package com.mealwise.ai;

import java.math.BigDecimal;

public record RecognitionCandidate(Long foodId, String name, BigDecimal quantity, String unit,
                                   double confidence, FoodNormalizer.MatchType matchType) {}
