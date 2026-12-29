package com.mealwise.module.recipe;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.Recipe;
import com.mealwise.entity.RecipeIngredient;
import com.mealwise.entity.RecipeStep;
import com.mealwise.mapper.FoodItemMapper;
import com.mealwise.mapper.InventoryMapper;
import com.mealwise.mapper.RecipeIngredientMapper;
import com.mealwise.mapper.RecipeMapper;
import com.mealwise.mapper.RecipeStepMapper;
import com.mealwise.module.family.HouseholdService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, rollbackFor = Exception.class)
public class RecipeServiceImpl implements RecipeService {
    private static final Map<String, String> SLOTS = Map.of(
            "早餐", "breakfast", "午餐", "lunch", "晚餐", "dinner", "点心", "snack");
    private static final BigDecimal MIN_QUANTITY = new BigDecimal("0.01");
    private final RecipeMapper recipes;
    private final RecipeIngredientMapper ingredients;
    private final RecipeStepMapper steps;
    private final FoodItemMapper foods;
    private final InventoryMapper inventory;
    private final HouseholdService households;
    private final Clock clock;

    private record FoodUnit(Long foodId, String unit) {
    }

    private record Stock(Map<Long, FoodItem> foods, List<Inventory> lots, Map<FoodUnit, BigDecimal> quantities) {
    }

    private LambdaQueryWrapper<Recipe> visibleTo(Long userId) {
        return Wrappers.<Recipe>lambdaQuery()
                .and(scope -> scope.ne(Recipe::getSource, "user").or().eq(Recipe::getCreatedBy, userId));
    }

    @Override
    public Page<Recipe> search(Long userId, String keyword, String mealType, String tag, int page, int size) {
        var query = visibleTo(userId);
        if (StringUtils.hasText(keyword)) {
            query.apply("LOCATE(LOWER({0}), LOWER(name)) > 0", keyword.strip());
        }
        if (StringUtils.hasText(mealType)) {
            String slot = SLOTS.getOrDefault(mealType.strip(), mealType.strip());
            String type = SLOTS.entrySet().stream().filter(entry -> entry.getValue().equals(slot))
                    .map(Map.Entry::getKey).findFirst().orElse(slot);
            query.in(Recipe::getMealType, type, slot);
        }
        if (StringUtils.hasText(tag)) {
            query.apply("JSON_CONTAINS(tags, JSON_QUOTE({0}))", tag.strip());
        }
        return recipes.selectPage(new Page<>(page, size), query.orderByAsc(Recipe::getId));
    }

    @Override
    public Map<Long, Recipe> visible(Long userId, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return recipes.selectList(visibleTo(userId).in(Recipe::getId, ids)).stream()
                .collect(toMap(Recipe::getId, Function.identity()));
    }

    @Override
    public Recipe require(Long userId, Long id) {
        var recipe = recipes.selectOne(visibleTo(userId).eq(Recipe::getId, id));
        if (recipe == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "菜谱不存在或已下架");
        }
        return recipe;
    }

    @Override
    public RecipeDetailVO detail(Long userId, Long id, Integer servings) {
        var menu = prepare(userId, id, servings, false);
        var ordered = steps.selectList(Wrappers.<RecipeStep>lambdaQuery().eq(RecipeStep::getRecipeId, id)
                .orderByAsc(RecipeStep::getStepNo, RecipeStep::getId));
        return new RecipeDetailVO(menu.recipe(), menu.portions(), menu.ingredients(), ordered);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Preparation prepare(Long userId, Long id, Integer servings, boolean lockStock) {
        var recipe = require(userId, id);
        var rows = ingredientRows(List.of(id));
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请检查菜谱份数和用料");
        }
        return prepareRecipe(recipe, servings, rows, loadStock(userId, rows, lockStock));
    }

    @Override
    public Map<Long, List<RecipeIngredientVO>> ingredientsForRecipes(Long userId, List<Long> ids) {
        var menu = visible(userId, ids);
        if (menu.isEmpty()) return Map.of();
        var rows = ingredientRows(menu.keySet());
        if (rows.isEmpty()) return Map.of();
        var stock = loadStock(userId, rows, false);
        var result = new HashMap<Long, List<RecipeIngredientVO>>();
        var grouped = rows.stream().collect(groupingBy(RecipeIngredient::getRecipeId));
        for (var entry : grouped.entrySet()) {
            var recipe = menu.get(entry.getKey());
            try {
                result.put(recipe.getId(), prepareRecipe(recipe, null, entry.getValue(), stock).ingredients());
            } catch (BizException invalidRecipe) {
                if (invalidRecipe.getErrorCode() != ErrorCode.INVALID_PARAM) throw invalidRecipe;
            }
        }
        return result;
    }

    private List<RecipeIngredient> ingredientRows(Collection<Long> ids) {
        return ingredients.selectList(Wrappers.<RecipeIngredient>lambdaQuery().in(RecipeIngredient::getRecipeId, ids)
                .orderByAsc(RecipeIngredient::getIsOptional, RecipeIngredient::getId));
    }

    private Stock loadStock(Long userId, List<RecipeIngredient> rows, boolean lockStock) {
        var foodIds = rows.stream().map(RecipeIngredient::getFoodId).collect(toSet());
        var names = foods.selectByIds(foodIds).stream().collect(toMap(FoodItem::getId, Function.identity()));
        var today = LocalDate.now(clock);
        var query = Wrappers.<Inventory>lambdaQuery().eq(Inventory::getUserId, households.inventoryOwner(userId))
                .in(Inventory::getFoodId, foodIds).in(Inventory::getStatus, 1, 2).gt(Inventory::getQuantity, 0)
                .and(valid -> valid.isNull(Inventory::getExpireDate).or().ge(Inventory::getExpireDate, today))
                .orderByAsc(Inventory::getFoodId, Inventory::getId).last(lockStock, "FOR UPDATE");
        var lots = inventory.selectList(query);
        lots.sort(Comparator.comparing(Inventory::getExpireDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Inventory::getId));
        var quantities = new HashMap<FoodUnit, BigDecimal>();
        for (var lot : lots) {
            quantities.merge(new FoodUnit(lot.getFoodId(), lot.getUnit()), lot.getQuantity(), BigDecimal::add);
        }
        return new Stock(names, lots, quantities);
    }

    private static Preparation prepareRecipe(Recipe recipe, Integer servings, List<RecipeIngredient> rows, Stock stock) {
        int base = Objects.requireNonNullElse(recipe.getServings(), 1);
        int portions = Objects.requireNonNullElse(servings, base);
        if (base < 1 || portions < 1 || portions > 20) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请检查菜谱份数和用料");
        }
        var remaining = new HashMap<>(stock.quantities());
        var lines = new ArrayList<RecipeIngredientVO>();
        for (var row : rows) {
            var food = stock.foods().get(row.getFoodId());
            if (food == null || row.getQuantity().signum() <= 0 || !StringUtils.hasText(row.getUnit())
                    || !row.getUnit().equals(food.getUnitDefault())
                    && (food.getUnitOptions() == null || !food.getUnitOptions().contains(row.getUnit()))) {
                throw new BizException(ErrorCode.INVALID_PARAM, "菜谱中有失效食材或无效用量");
            }
            var key = new FoodUnit(row.getFoodId(), row.getUnit());
            var needed = row.getQuantity().multiply(BigDecimal.valueOf(portions))
                    .divide(BigDecimal.valueOf(base), 2, RoundingMode.HALF_UP).max(MIN_QUANTITY);
            var available = remaining.getOrDefault(key, BigDecimal.ZERO);
            var missing = needed.subtract(available).max(BigDecimal.ZERO);
            if (row.getIsOptional() == 0) {
                remaining.put(key, available.subtract(needed).max(BigDecimal.ZERO));
            }
            lines.add(new RecipeIngredientVO(row.getId(), food.getId(), food.getName(), food.getCategory(), needed,
                    row.getUnit(), row.getIsOptional(), row.getSubstituteIds(), row.getNote(), available, missing));
        }
        return new Preparation(recipe, portions, lines, stock.lots());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RecipeDetailVO create(Long operatorId, RecipeDTO dto) {
        validateIngredients(dto.ingredients());
        var recipe = new Recipe();
        applyRecipe(recipe, dto);
        recipe.setSource("official");
        recipe.setCreatedBy(operatorId);
        recipes.insert(recipe);
        replaceDetails(recipe.getId(), dto);
        return detail(operatorId, recipe.getId(), recipe.getServings());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RecipeDetailVO update(Long operatorId, Long id, RecipeDTO dto) {
        var existing = recipes.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "菜谱不存在或已下架");
        }
        validateIngredients(dto.ingredients());
        applyRecipe(existing, dto);
        recipes.updateById(existing);
        ingredients.delete(Wrappers.<RecipeIngredient>lambdaQuery().eq(RecipeIngredient::getRecipeId, id));
        steps.delete(Wrappers.<RecipeStep>lambdaQuery().eq(RecipeStep::getRecipeId, id));
        replaceDetails(id, dto);
        return detail(operatorId, id, existing.getServings());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        var existing = recipes.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "菜谱不存在或已下架");
        }
        recipes.deleteById(id);
    }

    private void validateIngredients(List<RecipeDTO.IngredientInput> inputs) {
        var foodIds = inputs.stream().map(RecipeDTO.IngredientInput::foodId).collect(toSet());
        var found = foods.selectByIds(foodIds).stream().collect(toMap(FoodItem::getId, Function.identity()));
        for (var input : inputs) {
            var food = found.get(input.foodId());
            if (food == null) {
                throw new BizException(ErrorCode.FOOD_NOT_FOUND, "食材ID不存在：" + input.foodId());
            }
            String unit = input.unit().strip();
            if (!unit.equals(food.getUnitDefault())
                    && (food.getUnitOptions() == null || !food.getUnitOptions().contains(unit))) {
                throw new BizException(ErrorCode.INVALID_PARAM, "食材「" + food.getName() + "」不支持单位：" + unit);
            }
        }
    }

    private static void applyRecipe(Recipe recipe, RecipeDTO dto) {
        recipe.setName(dto.name().strip());
        recipe.setDescription(StringUtils.hasText(dto.description()) ? dto.description().strip() : null);
        recipe.setCuisineType(StringUtils.hasText(dto.cuisineType()) ? dto.cuisineType().strip() : "中餐");
        recipe.setMealType(StringUtils.hasText(dto.mealType()) ? dto.mealType().strip() : null);
        recipe.setCookingTime(Objects.requireNonNullElse(dto.cookingTime(), 20));
        recipe.setDifficulty(Objects.requireNonNullElse(dto.difficulty(), 1));
        recipe.setServings(Objects.requireNonNullElse(dto.servings(), 2));
        recipe.setTags(dto.tags() == null ? List.of() : dto.tags().stream().map(String::strip).filter(StringUtils::hasText).distinct().toList());
        recipe.setApplianceRequired(dto.applianceRequired() == null ? List.of()
                : dto.applianceRequired().stream().map(String::strip).filter(StringUtils::hasText).distinct().toList());
        recipe.setCoverImg(StringUtils.hasText(dto.coverImg()) ? dto.coverImg().strip() : null);
        recipe.setCalorieTotal(dto.calorieTotal());
    }

    private void replaceDetails(Long recipeId, RecipeDTO dto) {
        for (var input : dto.ingredients()) {
            var row = new RecipeIngredient();
            row.setRecipeId(recipeId);
            row.setFoodId(input.foodId());
            row.setQuantity(input.quantity());
            row.setUnit(input.unit().strip());
            row.setIsOptional(Boolean.TRUE.equals(input.isOptional()) ? 1 : 0);
            row.setSubstituteIds(input.substituteIds() == null ? List.of() : input.substituteIds());
            row.setNote(StringUtils.hasText(input.note()) ? input.note().strip() : null);
            ingredients.insert(row);
        }
        int seq = 1;
        for (var stepInput : dto.steps()) {
            var step = new RecipeStep();
            step.setRecipeId(recipeId);
            step.setStepNo(seq++);
            step.setDescription(stepInput.description().strip());
            step.setImgUrl(StringUtils.hasText(stepInput.imgUrl()) ? stepInput.imgUrl().strip() : null);
            step.setDurationSec(stepInput.durationSec());
            steps.insert(step);
        }
    }
}
