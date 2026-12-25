package com.mealwise.module.recipe;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeStep;
import java.util.List;

public record RecipeDetailVO(@JsonUnwrapped Recipe recipe, int portionCount,
                             List<RecipeIngredientVO> ingredients, List<RecipeStep> steps) {
}
