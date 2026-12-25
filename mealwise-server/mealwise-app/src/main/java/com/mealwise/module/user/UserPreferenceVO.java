package com.mealwise.module.user;

import java.util.List;
import java.util.Map;

public record UserPreferenceVO(Long userId, int spicyLevel, String dietType, List<Long> allergyIds,
                               List<Long> dislikeIds, List<String> flavorTags, int timeBudgetMin,
                               int timeBudgetWeekend, Map<Long, String> foodNames) {}
