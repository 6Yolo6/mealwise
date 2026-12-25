package com.mealwise.module.purchase;

import com.mealwise.common.exception.BizException;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeIngredient;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseShortagesTest {
    @Test
    void scalesAndMergesRequiredIngredientsThenSubtractsMatchingStock() {
        var first = recipe(1L, 2);
        var second = recipe(2L, 4);
        var ingredients = List.of(ingredient(1L, 10L, "克", "10"), ingredient(1L, 11L, "个", "2"),
                ingredient(2L, 10L, "克", "8"), ingredient(2L, 10L, "克", "4"));
        var stock = List.of(lot(10L, "克", "6"), lot(10L, "斤", "500"));

        var missing = PurchaseShortages.calculate(Map.of(1L, first, 2L, second), ingredients, stock, 4);

        assertThat(missing).containsExactlyInAnyOrderEntriesOf(Map.of(
                new PurchaseShortages.FoodUnit(10L, "克"), new BigDecimal("26.00"),
                new PurchaseShortages.FoodUnit(11L, "个"), new BigDecimal("4.00")));
    }

    @Test
    void skipsOptionalIngredientsAndAllowsOverstockToRemoveMissingRows() {
        var required = ingredient(1L, 10L, "克", "2");
        var optional = ingredient(1L, 12L, "克", "9");
        optional.setIsOptional(1);
        var stock = List.of(lot(10L, "克", "5"));

        var missing = PurchaseShortages.calculate(Map.of(1L, recipe(1L, 2)), List.of(required, optional), stock, null);

        assertThat(missing).isEmpty();
    }

    @Test
    void rejectsInvalidRecipeQuantitiesAndUnreasonableDefaultServings() {
        var noServings = recipe(1L, 21);
        assertThatThrownBy(() -> PurchaseShortages.calculate(Map.of(1L, noServings),
                List.of(ingredient(1L, 10L, "克", "1")), List.of(), null))
                .isInstanceOf(BizException.class);

        assertThatThrownBy(() -> PurchaseShortages.calculate(Map.of(1L, recipe(1L, 2)),
                List.of(ingredient(1L, 10L, " ", "1")), List.of(), null))
                .isInstanceOf(BizException.class);
    }

    private static Recipe recipe(long id, int servings) {
        var recipe = new Recipe();
        recipe.setId(id);
        recipe.setName("示例菜");
        recipe.setServings(servings);
        return recipe;
    }

    private static RecipeIngredient ingredient(long recipe, long food, String unit, String quantity) {
        var row = new RecipeIngredient();
        row.setRecipeId(recipe);
        row.setFoodId(food);
        row.setUnit(unit);
        row.setQuantity(new BigDecimal(quantity));
        row.setIsOptional(0);
        return row;
    }

    private static Inventory lot(long food, String unit, String quantity) {
        var row = new Inventory();
        row.setFoodId(food);
        row.setUnit(unit);
        row.setQuantity(new BigDecimal(quantity));
        return row;
    }
}
