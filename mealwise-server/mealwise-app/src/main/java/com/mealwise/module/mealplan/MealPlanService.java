package com.mealwise.module.mealplan;

import com.mealwise.entity.MealPlan;
import java.time.LocalDate;
import java.util.List;

public interface MealPlanService {
    List<MealPlanVO> list(Long userId, LocalDate startDate, LocalDate endDate);

    MealPlan detail(Long userId, Long id);

    MealPlan create(Long userId, MealPlanDTO input);

    MealPlan updateStatus(Long userId, Long id, MealStatusDTO input);

    void delete(Long userId, Long id);

    List<MealPlanVO> week(Long userId, WeekPlanDTO input);
}
