package com.mealwise.module.recommend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.mealwise.common.exception.BizException;
import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeIngredient;
import com.mealwise.entity.UserPreference;
import com.mealwise.module.recommend.RecommendResultVO.MissingItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecommendEngineTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final Map<Long, FoodItem> FOODS = Map.of(
            1L, food(1, "西红柿", "蔬菜"), 2L, food(2, "鸡蛋", "奶蛋"),
            3L, food(3, "盐", "调味料"), 4L, food(4, "牛肉", "肉类"),
            5L, food(5, "青椒", "蔬菜"), 6L, food(6, "花生", "其他"));
    private final RecommendEngine engine = new RecommendEngine();

    @Test
    void combinesBatchesByUnitAndReturnsShortfallsAtExactlySixtyPercent() {
        var inventory = List.of(stock(1, 1, "个"), stock(1, 1, "个"), stock(2, 1, "个"),
                stock(3, 5, "克"), stock(4, 70, "克"), stock(4, 100, "片"));
        var optional = need(1, 6, 10, "克");
        optional.setIsOptional(1);
        var ingredients = List.of(need(1, 1, 2, "个"), need(1, 2, 1, "个"), need(1, 3, 5, "克"),
                need(1, 4, 100, "克"), need(1, 5, 1, "个"), optional);

        var results = engine.recommend(context(inventory), List.of(recipe(1)), ingredients, 3);

        assertThat(results).hasSize(1);
        var first = results.getFirst();
        assertThat(first.coverageRate()).isEqualTo(0.6);
        assertThat(first.score()).isEqualTo(0.3);
        assertThat(first.coveredFoodNames()).containsExactly("西红柿", "鸡蛋", "盐");
        assertThat(first.missingItems()).containsExactly(
                new MissingItem(4L, "牛肉", BigDecimal.valueOf(30), "克"),
                new MissingItem(5L, "青椒", BigDecimal.ONE, "个"));
    }

    @Test
    void emptyInventoryCannotBeReplacedByALeftoverBonus() {
        var context = new RecommendEngine.Context(MONDAY, List.of(), Set.of(1L), null, Set.of(), FOODS);
        assertThat(engine.recommend(context, List.of(recipe(1)), List.of(need(1, 1, 1, "个")), 3)).isEmpty();
    }

    @Test
    void prioritizesFoodFromActiveLeftoverEvenWhenItsSourceRecipeIsOutsideTheMealSlot() {
        var inventory = List.of(stock(1, 1, "个"), stock(2, 1, "个"));
        var context = new RecommendEngine.Context(MONDAY, inventory, Set.of(99L), null, Set.of(), FOODS);
        var ingredients = List.of(need(1, 1, 1, "个"), need(2, 2, 1, "个"), need(99, 2, 1, "个"));

        var results = engine.recommend(context, List.of(recipe(1), recipe(2)), ingredients, 3);

        assertThat(results).extracting(RecommendResultVO::recipeId).containsExactly(2L, 1L);
        assertThat(results.getFirst().score()).isEqualTo(0.8);
        assertThat(results.getFirst().matchReasonTags()).contains("消灭剩菜");
    }

    @Test
    void prioritizesFoodExpiringInTwoDaysButNotThree() {
        var tomato = stock(1, 1, "个");
        tomato.setExpireDate(MONDAY.plusDays(3));
        var egg = stock(2, 1, "个");
        egg.setExpireDate(MONDAY.plusDays(2));
        var ingredients = List.of(need(1, 1, 1, "个"), need(2, 2, 1, "个"));

        var results = engine.recommend(context(List.of(tomato, egg)), List.of(recipe(1), recipe(2)), ingredients, 3);

        assertThat(results).extracting(RecommendResultVO::recipeId).containsExactly(2L, 1L);
        assertThat(results.getFirst().score()).isEqualTo(0.55);
        assertThat(results.getFirst().matchReasonTags()).contains("消耗临期鸡蛋");
        assertThat(results.getLast().score()).isEqualTo(0.5);
    }

    @Test
    void optionalLeftoverCanBoostARecipeWithoutChangingCoverageUnlessDisliked() {
        var preference = new UserPreference();
        var context = new RecommendEngine.Context(MONDAY, List.of(stock(1, 1, "个")), Set.of(99L),
                preference, Set.of(), FOODS);
        var optional = need(1, 2, 1, "个");
        optional.setIsOptional(1);
        var ingredients = List.of(need(1, 1, 1, "个"), optional, need(99, 2, 1, "个"));

        var first = engine.recommend(context, List.of(recipe(1)), ingredients, 3).getFirst();
        assertThat(first.coverageRate()).isEqualTo(1);
        assertThat(first.score()).isEqualTo(0.8);
        preference.setDislikeIds(List.of(2L));
        assertThat(engine.recommend(context, List.of(recipe(1)), ingredients, 3).getFirst().score()).isEqualTo(0.5);
    }

    @Test
    void excludesUnderSixtyPercentDuplicatedDemandAndOptionalOnlyRecipes() {
        var inventory = List.of(stock(1, 1, "个"));
        var optional = need(3, 1, 1, "个");
        optional.setIsOptional(1);
        var ingredients = List.of(need(1, 1, 1, "个"), need(1, 2, 1, "个"),
                need(2, 1, 1, "个"), need(2, 1, 1, "个"), optional);

        assertThat(engine.recommend(context(inventory), List.of(recipe(1), recipe(2), recipe(3)), ingredients, 3))
                .isEmpty();
    }

    @Test
    void checksAllergensEvenWhenOptionalButAllowsOptionalDislikes() {
        var preference = new UserPreference();
        preference.setAllergyIds(List.of(6L));
        preference.setDislikeIds(List.of(2L));
        var context = new RecommendEngine.Context(MONDAY, List.of(stock(1, 1, "个"), stock(2, 1, "个")),
                Set.of(), preference, Set.of(), FOODS);
        var peanut = need(1, 6, 1, "克");
        peanut.setIsOptional(1);
        var egg = need(2, 2, 1, "个");
        egg.setIsOptional(1);
        var ingredients = List.of(need(1, 1, 1, "个"), peanut, need(2, 1, 1, "个"), egg, need(3, 2, 1, "个"));

        var results = engine.recommend(context, List.of(recipe(1), recipe(2), recipe(3)), ingredients, 3);

        assertThat(results).extracting(RecommendResultVO::recipeId).containsExactly(2L);
    }

    @Test
    void enforcesTimeEquipmentAndDietBeforeRanking() {
        var preference = new UserPreference();
        preference.setTimeBudgetMin(10);
        preference.setTimeBudgetWeekend(15);
        preference.setDietType("vegetarian");
        var inventory = List.of(stock(1, 1, "个"), stock(2, 1, "个"), stock(4, 50, "克"));
        var roasted = recipe(1);
        roasted.setApplianceRequired(List.of("烤箱", "料理机"));
        var recipes = List.of(roasted, recipe(2), recipe(3));
        var ingredients = List.of(need(1, 1, 1, "个"), need(2, 2, 1, "个"), need(3, 4, 50, "克"));
        var weekday = new RecommendEngine.Context(MONDAY, inventory, Set.of(), preference, Set.of("烤箱"), FOODS);
        var weekend = new RecommendEngine.Context(MONDAY.minusDays(1), inventory, Set.of(), preference, Set.of("烤箱"), FOODS);

        assertThat(engine.recommend(weekday, recipes, ingredients, 3)).isEmpty();
        assertThat(engine.recommend(weekend, recipes, ingredients, 3)).extracting(RecommendResultVO::recipeId)
                .containsExactly(2L);
    }

    @Test
    void scoresTheFractionOfPreferredTagsAndLimitsAfterSorting() {
        var preference = new UserPreference();
        preference.setFlavorTags(List.of("清淡", "酸甜"));
        var context = new RecommendEngine.Context(MONDAY, List.of(stock(1, 1, "个")),
                Set.of(), preference, Set.of(), FOODS);
        var preferred = recipe(2);
        preferred.setTags(List.of("清淡", "快手菜"));
        var ingredients = List.of(need(1, 1, 1, "个"), need(2, 1, 1, "个"));

        var results = engine.recommend(context, List.of(recipe(1), preferred), ingredients, 1);

        assertThat(results).extracting(RecommendResultVO::recipeId).containsExactly(2L);
        assertThat(results.getFirst().score()).isCloseTo(0.575, within(1e-10));
        assertThat(results.getFirst().matchReasonTags()).contains("符合口味偏好", "快手菜");
    }

    @Test
    void defaultsToThreeResultsAcrossMealsAndRejectsUnknownSlots() {
        var query = new RecommendQueryDTO(null, null);
        assertThat(query.topN()).isEqualTo(3);
        assertThat(query.mealType()).isNull();
        assertThat(new RecommendQueryDTO("dinner", 3).mealType()).isEqualTo("晚餐");
        assertThatThrownBy(() -> new RecommendQueryDTO("unknown", 3).mealType()).isInstanceOf(BizException.class);
    }

    private RecommendEngine.Context context(List<Inventory> inventory) {
        return new RecommendEngine.Context(MONDAY, inventory, Set.of(), null, Set.of(), FOODS);
    }

    private static FoodItem food(long foodId, String name, String category) {
        var food = new FoodItem();
        food.setId(foodId);
        food.setName(name);
        food.setCategory(category);
        return food;
    }

    private Recipe recipe(long recipeId) {
        var recipe = new Recipe();
        recipe.setId(recipeId);
        recipe.setName("菜谱" + recipeId);
        recipe.setCookingTime(15);
        return recipe;
    }

    private RecipeIngredient need(long recipeId, long foodId, int quantity, String unit) {
        var item = new RecipeIngredient();
        item.setRecipeId(recipeId);
        item.setFoodId(foodId);
        item.setQuantity(BigDecimal.valueOf(quantity));
        item.setUnit(unit);
        item.setIsOptional(0);
        return item;
    }

    private Inventory stock(long foodId, int quantity, String unit) {
        var item = new Inventory();
        item.setFoodId(foodId);
        item.setQuantity(BigDecimal.valueOf(quantity));
        item.setUnit(unit);
        item.setStatus(1);
        return item;
    }
}
