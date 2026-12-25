package com.mealwise.module.recommend;

import com.mealwise.entity.Recipe;
import com.mealwise.module.mealplan.WeekPlanDTO;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface RecommendService {
    List<RecommendResultVO> recommend(Long userId, RecommendQueryDTO query);

    List<RecommendResultVO> recommendForReminder(Long userId, Set<Long> forcedFoodIds);

    Map<LocalDate, List<Recipe>> weeklyMenu(Long userId, WeekPlanDTO input);
}
