package com.mealwise.module.mealplan;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.mealwise.entity.MealPlan;

public record MealPlanVO(@JsonUnwrapped MealPlan plan, String recipeName, String coverImg, Integer cookingTime) {
}
