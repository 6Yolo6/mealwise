package com.mealwise.module.recipe;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Recipe;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface RecipeService {
    record Preparation(Recipe recipe, int portions, List<RecipeIngredientVO> ingredients, List<Inventory> lots) {
    }

    Page<Recipe> search(Long userId, String keyword, String mealType, String tag, int page, int size);

    Map<Long, Recipe> visible(Long userId, Collection<Long> ids);

    Map<Long, List<RecipeIngredientVO>> ingredientsForRecipes(Long userId, List<Long> ids);

    Recipe require(Long userId, Long id);

    RecipeDetailVO detail(Long userId, Long id, Integer servings);

    Preparation prepare(Long userId, Long id, Integer servings, boolean lockStock);

    RecipeDetailVO create(Long operatorId, RecipeDTO dto);

    RecipeDetailVO update(Long operatorId, Long id, RecipeDTO dto);

    void delete(Long id);
}
