package com.mealwise.module.recommend;

import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Leftover;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeIngredient;
import com.mealwise.entity.UserAppliance;
import com.mealwise.entity.UserPreference;
import com.mealwise.mapper.FoodItemMapper;
import com.mealwise.mapper.InventoryMapper;
import com.mealwise.mapper.LeftoverMapper;
import com.mealwise.mapper.RecipeIngredientMapper;
import com.mealwise.mapper.RecipeMapper;
import com.mealwise.mapper.UserApplianceMapper;
import com.mealwise.mapper.UserPreferenceMapper;
import com.mealwise.module.family.HouseholdService;
import com.mealwise.module.mealplan.WeekPlanDTO;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true, rollbackFor = Exception.class)
public class RecommendServiceImpl implements RecommendService {
    private final InventoryMapper inventoryMapper;
    private final LeftoverMapper leftoverMapper;
    private final UserPreferenceMapper preferenceMapper;
    private final UserApplianceMapper applianceMapper;
    private final RecipeMapper recipeMapper;
    private final RecipeIngredientMapper ingredientMapper;
    private final FoodItemMapper foodMapper;
    private final RecommendEngine engine;
    private final Clock clock;
    private final HouseholdService households;
    private final RecommendationCopy copy;

    private record Menu(List<Recipe> recipes, List<Inventory> inventory, List<Leftover> leftovers,
                        List<RecipeIngredient> ingredients, Map<Long, FoodItem> foods,
                        UserPreference preference, Set<String> appliances) {
        RecommendEngine.Context context(LocalDate date) {
            var usable = inventory.stream().filter(item -> item.getExpireDate() == null
                    || !item.getExpireDate().isBefore(date)).toList();
            var active = leftovers.stream().filter(row -> row.getExpireDate() == null
                    || !row.getExpireDate().isBefore(date)).map(Leftover::getRecipeId).collect(toSet());
            return new RecommendEngine.Context(date, usable, active, preference, appliances, foods);
        }
    }

    @Override
    public List<RecommendResultVO> recommend(Long userId, RecommendQueryDTO query) {
        var menu = load(userId, query);
        if (menu == null) {
            return List.of();
        }
        var context = menu.context(LocalDate.now(clock));
        var results = engine.recommend(context, menu.recipes(), menu.ingredients(), query.topN());
        if (results.isEmpty() && Boolean.TRUE.equals(query.includeNearMatches())) {
            results = engine.forPlanning(context, menu.recipes(), menu.ingredients()).stream()
                    .filter(recipe -> !recipe.coveredFoodNames().isEmpty() && recipe.missingItems().size() == 1)
                    .limit(query.topN()).toList();
        }
        log.info("recommend generated userId={} mealSlot={} candidates={} results={}",
                userId, query.mealSlot(), menu.recipes().size(), results.size());
        return results.stream().map(copy::withSuggestion).toList();
    }

    @Override
    public List<RecommendResultVO> recommendForReminder(Long userId, Set<Long> forcedFoodIds) {
        var menu = load(userId, new RecommendQueryDTO("random", 3));
        if (menu == null) {
            return List.of();
        }
        var matching = menu.ingredients().stream().filter(row -> row.getIsOptional() == 0
                && forcedFoodIds.contains(row.getFoodId())).map(RecipeIngredient::getRecipeId).collect(toSet());
        var candidates = menu.recipes().stream().filter(recipe -> forcedFoodIds.isEmpty()
                || matching.contains(recipe.getId())).toList();
        return engine.recommend(menu.context(LocalDate.now(clock)), candidates, menu.ingredients(), 3);
    }

    @Override
    public Map<LocalDate, List<Recipe>> weeklyMenu(Long userId, WeekPlanDTO input) {
        var menu = load(userId, null);
        if (menu == null) {
            return Map.of();
        }
        var options = input.preferences();
        if (options != null) {
            var preference = menu.preference();
            if (options.timeBudgetMin() != null) {
                preference.setTimeBudgetMin(options.timeBudgetMin());
            }
            if (options.timeBudgetWeekend() != null) {
                preference.setTimeBudgetWeekend(options.timeBudgetWeekend());
            }
            if (options.flavorTags() != null) {
                preference.setFlavorTags(options.flavorTags());
            }
        }
        var byId = menu.recipes().stream().collect(toMap(Recipe::getId, Function.identity()));
        var result = new LinkedHashMap<LocalDate, List<Recipe>>();
        for (int day = 0; day < 7; day++) {
            LocalDate date = input.startDate().plusDays(day);
            var ranked = engine.forPlanning(menu.context(date), menu.recipes(), menu.ingredients());
            result.put(date, ranked.stream().map(row -> byId.get(row.recipeId())).toList());
        }
        return result;
    }

    private Menu load(Long userId, RecommendQueryDTO query) {
        LocalDate today = LocalDate.now(clock);
        var inventory = inventoryMapper.selectList(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getUserId, households.inventoryOwner(userId))
                .isNotNull(Inventory::getFoodId)
                .in(Inventory::getStatus, 1, 2).gt(Inventory::getQuantity, 0)
                .and(valid -> valid.isNull(Inventory::getExpireDate).or().ge(Inventory::getExpireDate, today)));
        var recipes = query != null ? findCandidates(userId, inventory, query.mealSlot(), query.mealType())
                : recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                    .and(scope -> scope.ne(Recipe::getSource, "user").or().eq(Recipe::getCreatedBy, userId)));
        if (recipes.isEmpty()) {
            log.info("recommend generated userId={} candidates=0 results=0", userId);
            return null;
        }

        var leftovers = leftoverMapper.selectList(Wrappers.<Leftover>lambdaQuery()
                .select(Leftover::getRecipeId, Leftover::getExpireDate)
                .eq(Leftover::getUserId, userId).eq(Leftover::getStatus, "active")
                .and(valid -> valid.isNull(Leftover::getExpireDate).or().ge(Leftover::getExpireDate, today)));
        var recipeIds = new HashSet<Long>();
        leftovers.forEach(row -> recipeIds.add(row.getRecipeId()));
        recipes.forEach(recipe -> recipeIds.add(recipe.getId()));
        var ingredients = ingredientMapper.selectList(Wrappers.<RecipeIngredient>lambdaQuery()
                .in(RecipeIngredient::getRecipeId, recipeIds).orderByAsc(RecipeIngredient::getId));
        if (ingredients.isEmpty()) {
            return null;
        }
        var foodIds = ingredients.stream().map(RecipeIngredient::getFoodId).collect(toSet());
        var foods = foodMapper.selectList(Wrappers.<FoodItem>lambdaQuery()
                .select(FoodItem::getId, FoodItem::getName, FoodItem::getCategory).in(FoodItem::getId, foodIds))
                .stream().collect(toMap(FoodItem::getId, Function.identity()));
        var preference = preferenceMapper.selectOne(Wrappers.<UserPreference>lambdaQuery()
                .eq(UserPreference::getUserId, userId));
        var appliances = applianceMapper.selectList(Wrappers.<UserAppliance>lambdaQuery()
                .select(UserAppliance::getAppliance).eq(UserAppliance::getUserId, userId))
                .stream().map(UserAppliance::getAppliance).collect(toSet());

        return new Menu(recipes, inventory, leftovers, ingredients, foods,
                Objects.requireNonNullElseGet(preference, UserPreference::new), appliances);
    }

    private List<Recipe> findCandidates(Long userId, List<Inventory> inventory, String mealSlot, String mealType) {
        if (inventory.isEmpty()) {
            return List.of();
        }
        Set<Long> foodIds = inventory.stream().map(Inventory::getFoodId).collect(toSet());
        var ids = ingredientMapper.selectList(Wrappers.<RecipeIngredient>lambdaQuery()
                .select(RecipeIngredient::getRecipeId).eq(RecipeIngredient::getIsOptional, 0)
                .in(RecipeIngredient::getFoodId, foodIds))
                .stream().map(RecipeIngredient::getRecipeId).collect(toSet());
        if (ids.isEmpty()) {
            return List.of();
        }
        return recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery().in(Recipe::getId, ids)
                .and(scope -> scope.ne(Recipe::getSource, "user").or().eq(Recipe::getCreatedBy, userId))
                .and(mealType != null, slot -> slot.in(Recipe::getMealType, mealType, mealSlot)
                        .or().isNull(Recipe::getMealType)));
    }
}
