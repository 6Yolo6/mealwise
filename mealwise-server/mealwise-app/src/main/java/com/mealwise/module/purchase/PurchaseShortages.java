package com.mealwise.module.purchase;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeIngredient;
import com.mealwise.mapper.InventoryMapper;
import com.mealwise.mapper.RecipeIngredientMapper;
import com.mealwise.module.family.HouseholdService;
import com.mealwise.module.recipe.RecipeService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PurchaseShortages {
    private final RecipeService recipes;
    private final RecipeIngredientMapper ingredients;
    private final InventoryMapper inventory;
    private final HouseholdService households;
    private final Clock clock;

    record FoodUnit(Long foodId, String unit) {}
    record Plan(String title, Map<FoodUnit, BigDecimal> missing) {}

    Plan plan(Long userId, PurchaseDTO.Recipes input) {
        var ids = new LinkedHashSet<>(input.recipeIds());
        var available = recipes.visible(userId, ids);
        if (available.size() != ids.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "菜谱不存在或已下架");
        }
        var required = ingredients.selectList(Wrappers.<RecipeIngredient>lambdaQuery()
                .in(RecipeIngredient::getRecipeId, ids).eq(RecipeIngredient::getIsOptional, 0)
                .orderByAsc(RecipeIngredient::getId));
        if (required.stream().map(RecipeIngredient::getRecipeId).distinct().count() != ids.size()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "所选菜谱缺少必要用料信息");
        }
        var today = LocalDate.now(clock);
        var stock = inventory.selectList(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getUserId, households.inventoryOwner(userId))
                .in(Inventory::getFoodId, required.stream().map(RecipeIngredient::getFoodId).distinct().toList())
                .in(Inventory::getStatus, 1, 2).gt(Inventory::getQuantity, 0)
                .and(valid -> valid.isNull(Inventory::getExpireDate).or().ge(Inventory::getExpireDate, today)));
        var missing = calculate(available, required, stock, input.servings());
        if (missing.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "家里食材已经够了，无需补货");
        }
        String first = available.get(ids.getFirst()).getName();
        String suffix = ids.size() == 1 ? " · 补货" : "等 " + ids.size() + " 道菜 · 补货";
        String title = first.length() > 100 ? first.substring(0, 100) + "…" : first;
        return new Plan(title + suffix, missing);
    }

    static Map<FoodUnit, BigDecimal> calculate(Map<Long, Recipe> recipes, List<RecipeIngredient> required,
                                                List<Inventory> stock, Integer servings) {
        var missing = new LinkedHashMap<FoodUnit, BigDecimal>();
        for (var ingredient : required) {
            if (Integer.valueOf(1).equals(ingredient.getIsOptional())) continue;
            int base = Objects.requireNonNullElse(recipes.get(ingredient.getRecipeId()).getServings(), 1);
            var quantity = ingredient.getQuantity();
            if (base < 1 || (servings == null && base > 20) || quantity == null || quantity.signum() <= 0
                    || ingredient.getUnit() == null || ingredient.getUnit().isBlank()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "菜谱份量或用量无效");
            }
            var scaled = quantity.multiply(BigDecimal.valueOf(servings == null ? base : servings))
                    .divide(BigDecimal.valueOf(base), 2, RoundingMode.HALF_UP).max(new BigDecimal("0.01"));
            missing.merge(new FoodUnit(ingredient.getFoodId(), ingredient.getUnit().strip()), scaled, BigDecimal::add);
        }
        for (var lot : stock) {
            var key = new FoodUnit(lot.getFoodId(), lot.getUnit());
            missing.computeIfPresent(key, (ignored, needed) -> needed.subtract(lot.getQuantity()));
        }
        missing.values().removeIf(quantity -> quantity.signum() <= 0);
        if (missing.values().stream().anyMatch(quantity -> quantity.compareTo(new BigDecimal("99999999.99")) > 0)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "采购数量过大，请分批选菜");
        }
        return missing;
    }
}
