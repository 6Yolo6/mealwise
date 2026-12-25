package com.mealwise.module.recommend;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toSet;

import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeIngredient;
import com.mealwise.entity.UserPreference;
import com.mealwise.module.recommend.RecommendResultVO.MissingItem;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class RecommendEngine {
    private static final double MIN_COVERAGE = 0.60;
    private static final Comparator<RecommendResultVO> BY_SCORE = Comparator
            .comparingDouble(RecommendResultVO::score).reversed().thenComparing(RecommendResultVO::recipeId);

    public record Context(LocalDate today, List<Inventory> inventory, Set<Long> leftoverRecipeIds,
                          UserPreference preference, Set<String> appliances, Map<Long, FoodItem> foods) {
        public Context {
            preference = Objects.requireNonNullElseGet(preference, UserPreference::new);
        }

        int timeBudget() {
            boolean weekend = today.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) >= 0;
            return weekend ? Objects.requireNonNullElse(preference.getTimeBudgetWeekend(), 60)
                    : Objects.requireNonNullElse(preference.getTimeBudgetMin(), 30);
        }
    }

    private record FoodUnit(Long foodId, String unit) {
    }

    private record Stock(Map<FoodUnit, BigDecimal> quantities, Set<FoodUnit> expiring, Set<Long> forcedFoodIds) {
        static Stock from(Context context, List<RecipeIngredient> ingredients) {
            var quantities = new HashMap<FoodUnit, BigDecimal>();
            var expiring = new HashSet<FoodUnit>();
            var soon = context.today().plusDays(2);
            for (var item : context.inventory()) {
                var key = new FoodUnit(item.getFoodId(), item.getUnit());
                quantities.merge(key, item.getQuantity(), BigDecimal::add);
                if (item.getExpireDate() != null && !item.getExpireDate().isAfter(soon)) {
                    expiring.add(key);
                }
            }
            var forced = ingredients.stream().filter(item -> context.leftoverRecipeIds().contains(item.getRecipeId()))
                    .map(RecipeIngredient::getFoodId).collect(toSet());
            return new Stock(quantities, expiring, forced);
        }
    }

    public List<RecommendResultVO> recommend(Context context, List<Recipe> recipes,
                                              List<RecipeIngredient> ingredients, int topN) {
        if (context.inventory().isEmpty()) {
            return List.of();
        }
        return rank(context, recipes, ingredients, topN, MIN_COVERAGE);
    }

    List<RecommendResultVO> forPlanning(Context context, List<Recipe> recipes, List<RecipeIngredient> ingredients) {
        return rank(context, recipes, ingredients, recipes.size(), 0);
    }

    private List<RecommendResultVO> rank(Context context, List<Recipe> recipes, List<RecipeIngredient> ingredients,
                                         int topN, double minimumCoverage) {
        var byRecipe = ingredients.stream().collect(groupingBy(RecipeIngredient::getRecipeId));
        var stock = Stock.from(context, ingredients);
        int budget = context.timeBudget();
        return recipes.stream()
                .filter(recipe -> recipe.getCookingTime() != null && recipe.getCookingTime() <= budget)
                .filter(recipe -> context.appliances().containsAll(orEmpty(recipe.getApplianceRequired())))
                .map(recipe -> evaluate(recipe, byRecipe.getOrDefault(recipe.getId(), List.of()), context, stock))
                .filter(result -> result != null && result.coverageRate() >= minimumCoverage)
                .sorted(BY_SCORE).limit(topN).toList();
    }

    private RecommendResultVO evaluate(Recipe recipe, List<RecipeIngredient> ingredients, Context context, Stock stock) {
        var preference = context.preference();
        var required = new LinkedHashMap<FoodUnit, BigDecimal>();
        boolean usesLeftover = false;
        for (var item : ingredients) {
            var food = context.foods().get(item.getFoodId());
            boolean optional = Integer.valueOf(1).equals(item.getIsOptional());
            boolean disliked = orEmpty(preference.getDislikeIds()).contains(item.getFoodId());
            if (food == null || orEmpty(preference.getAllergyIds()).contains(item.getFoodId())
                    || !optional && (disliked || item.getQuantity().signum() <= 0)
                    || !dietAllows(preference.getDietType(), food, recipe)) {
                return null;
            }
            usesLeftover |= !disliked && stock.forcedFoodIds().contains(item.getFoodId());
            if (!optional) {
                required.merge(new FoodUnit(item.getFoodId(), item.getUnit()), item.getQuantity(), BigDecimal::add);
            }
        }
        if (required.isEmpty()) {
            return null;
        }

        var covered = new ArrayList<String>();
        var missing = new ArrayList<MissingItem>();
        var reasons = new ArrayList<String>();
        boolean usesExpiring = false;
        for (var entry : required.entrySet()) {
            var key = entry.getKey();
            String name = context.foods().get(key.foodId()).getName();
            var shortage = entry.getValue().subtract(stock.quantities().getOrDefault(key, BigDecimal.ZERO));
            if (shortage.signum() > 0) {
                missing.add(new MissingItem(key.foodId(), name, shortage, key.unit()));
            } else {
                covered.add(name);
                if (stock.expiring().contains(key)) {
                    usesExpiring = true;
                    reasons.add("消耗临期" + name);
                }
            }
        }
        double coverage = (double) covered.size() / required.size();
        var tags = orEmpty(recipe.getTags());
        var preferred = new HashSet<>(orEmpty(preference.getFlavorTags()));
        double tagMatch = preferred.isEmpty() ? 0
                : (double) preferred.stream().filter(tags::contains).count() / preferred.size();
        double score = coverage * 0.5 + (usesLeftover ? 0.3 : 0) + tagMatch * 0.15 + (usesExpiring ? 0.05 : 0);
        if (usesLeftover) {
            reasons.addFirst("消灭剩菜");
        }
        if (tagMatch > 0) {
            reasons.add("符合口味偏好");
        }
        if (tags.contains("快手菜")) {
            reasons.add("快手菜");
        }
        reasons.add(missing.isEmpty() ? "食材齐全" : "库存覆盖" + Math.round(coverage * 100) + "%");
        return new RecommendResultVO(recipe.getId(), recipe.getName(), recipe.getCoverImg(), recipe.getCookingTime(),
                coverage, covered, missing, score, reasons, null);
    }

    private boolean dietAllows(String diet, FoodItem food, Recipe recipe) {
        boolean meat = "肉类".equals(food.getCategory());
        boolean seafood = "水产".equals(food.getCategory());
        return switch (Objects.requireNonNullElse(diet, "normal")) {
            case "vegetarian" -> !meat && !seafood;
            case "vegan" -> !meat && !seafood && !"奶蛋".equals(food.getCategory()) && !food.getName().contains("蜂蜜");
            case "halal" -> !food.getName().contains("猪") && !food.getName().contains("酒")
                    && (!meat || orEmpty(recipe.getTags()).contains("清真"));
            default -> true;
        };
    }

    private static <T> List<T> orEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }
}
