package com.mealwise.module.mealplan;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.InventoryLog;
import com.mealwise.entity.MealPlan;
import com.mealwise.entity.Recipe;
import com.mealwise.mapper.InventoryLogMapper;
import com.mealwise.mapper.InventoryMapper;
import com.mealwise.mapper.MealPlanMapper;
import com.mealwise.module.leftover.LeftoverDTO;
import com.mealwise.module.leftover.LeftoverService;
import com.mealwise.module.recipe.RecipeService;
import com.mealwise.module.recommend.RecommendService;
import com.mealwise.module.user.AccountMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class MealPlanServiceImpl implements MealPlanService {
    private static final List<String> SLOTS = List.of("breakfast", "lunch", "dinner", "snack");
    private static final Map<String, String> MEALS = Map.of("breakfast", "早餐", "lunch", "午餐", "dinner", "晚餐");
    private final MealPlanMapper plans;
    private final AccountMapper owners;
    private final InventoryMapper inventory;
    private final InventoryLogMapper logs;
    private final RecipeService recipes;
    private final LeftoverService leftovers;
    private final RecommendService recommendations;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<MealPlanVO> list(Long userId, LocalDate startDate, LocalDate endDate) {
        LocalDate start = Objects.requireNonNullElse(startDate, LocalDate.now(clock));
        LocalDate end = Objects.requireNonNullElse(endDate, start.plusDays(6));
        if (end.isBefore(start) || end.isAfter(start.plusDays(365))) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请选择一年内的有效日期范围");
        }
        var rows = plans.selectList(Wrappers.<MealPlan>lambdaQuery().eq(MealPlan::getUserId, userId)
                .between(MealPlan::getPlanDate, start, end).orderByAsc(MealPlan::getId));
        rows.sort(Comparator.comparing(MealPlan::getPlanDate).thenComparingInt(row -> SLOTS.indexOf(row.getMealSlot())));
        var names = recipes.visible(userId, rows.stream().map(MealPlan::getRecipeId).distinct().toList());
        return rows.stream().map(row -> {
            var recipe = names.get(row.getRecipeId());
            return recipe == null ? new MealPlanVO(row, "已下架菜谱", null, null)
                    : new MealPlanVO(row, recipe.getName(), recipe.getCoverImg(), recipe.getCookingTime());
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MealPlan detail(Long userId, Long id) {
        return find(userId, id, false);
    }

    private MealPlan find(Long userId, Long id, boolean lock) {
        var row = plans.selectOne(Wrappers.<MealPlan>lambdaQuery().eq(MealPlan::getUserId, userId)
                .eq(MealPlan::getId, id).last(lock, "FOR UPDATE"));
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "备餐记录不存在");
        }
        return row;
    }

    @Override
    public MealPlan create(Long userId, MealPlanDTO input) {
        lockOwner(userId);
        var recipe = recipes.require(userId, input.recipeId());
        int servings = input.servings() != null ? input.servings() : Objects.requireNonNullElse(recipe.getServings(), 1);
        if (input.reuseExisting()) {
            var active = plans.selectOne(Wrappers.<MealPlan>lambdaQuery().eq(MealPlan::getUserId, userId)
                    .eq(MealPlan::getPlanDate, input.planDate()).eq(MealPlan::getMealSlot, input.mealSlot())
                    .eq(MealPlan::getRecipeId, input.recipeId()).eq(MealPlan::getServings, servings)
                    .in(MealPlan::getStatus, "planned", "cooking").orderByAsc(MealPlan::getStatus, MealPlan::getId)
                    .last("LIMIT 1 FOR UPDATE"));
            if (active != null) {
                return active;
            }
        }
        return insert(userId, input.planDate(), input.mealSlot(), recipe, servings, input.note());
    }

    private MealPlan insert(Long userId, LocalDate date, String slot, Recipe recipe, int servings, String note) {
        if (servings < 1 || servings > 20) {
            throw new BizException(ErrorCode.INVALID_PARAM, "每餐限 1 至 20 人份");
        }
        var row = new MealPlan();
        row.setUserId(userId);
        row.setPlanDate(date);
        row.setMealSlot(slot);
        row.setRecipeId(recipe.getId());
        row.setServings(servings);
        row.setStatus("planned");
        row.setNote(note);
        verify(plans.insert(row));
        return row;
    }

    @Override
    public MealPlan updateStatus(Long userId, Long id, MealStatusDTO input) {
        var row = find(userId, id, true);
        var status = row.getStatus();
        if (input.status().equals(status)) {
            return row;
        }
        if ("cooking".equals(input.status()) && "planned".equals(status)) {
            recipes.require(userId, row.getRecipeId());
            row.setStartedAt(LocalDateTime.now(clock));
        } else if ("done".equals(input.status()) && "cooking".equals(status)) {
            consume(row);
            if (StringUtils.hasText(input.leftoverDesc())) {
                leftovers.create(userId, new LeftoverDTO(row.getRecipeId(), input.leftoverDesc(),
                        input.quantityDesc(), input.storageType(), input.expireDate()), id);
            }
            row.setFinishedAt(LocalDateTime.now(clock));
        } else if (!"skipped".equals(input.status()) || !("planned".equals(status) || "cooking".equals(status))) {
            throw new BizException(ErrorCode.CONFLICT, "当前备餐状态不允许此操作");
        }
        row.setStatus(input.status());
        verify(plans.updateById(row));
        return row;
    }

    private void consume(MealPlan plan) {
        var menu = recipes.prepare(plan.getUserId(), plan.getRecipeId(), plan.getServings(), true);
        var required = menu.ingredients().stream().filter(row -> row.isOptional() == 0).toList();
        if (required.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "菜谱缺少必需用料");
        }
        for (var row : required) {
            if (row.missingQuantity().signum() > 0) {
                throw new BizException(ErrorCode.CONFLICT, row.foodName() + "还缺 "
                        + row.missingQuantity().stripTrailingZeros().toPlainString() + row.unit() + "，请先补充库存");
            }
        }
        for (var row : required) {
            BigDecimal remaining = row.quantity();
            for (var lot : menu.lots()) {
                if (!row.foodId().equals(lot.getFoodId()) || !row.unit().equals(lot.getUnit())
                        || lot.getQuantity().signum() <= 0) {
                    continue;
                }
                var used = remaining.min(lot.getQuantity());
                deduct(plan, lot, used);
                remaining = remaining.subtract(used);
                if (remaining.signum() == 0) {
                    break;
                }
            }
            if (remaining.signum() > 0) {
                throw new BizException(ErrorCode.CONFLICT, "库存已变化，请重新核对用料");
            }
        }
    }

    private void deduct(MealPlan plan, Inventory lot, BigDecimal used) {
        var after = lot.getQuantity().subtract(used);
        var change = Wrappers.<Inventory>lambdaUpdate().eq(Inventory::getUserId, lot.getUserId())
                .eq(Inventory::getId, lot.getId()).eq(Inventory::getQuantity, lot.getQuantity())
                .set(Inventory::getQuantity, after).set(after.signum() == 0, Inventory::getStatus, 4);
        verify(inventory.update(change));
        lot.setQuantity(after);
        var record = new InventoryLog();
        record.setInventoryId(lot.getId());
        record.setUserId(lot.getUserId());
        record.setChangeType("CONSUME");
        record.setDelta(used.negate());
        record.setQuantityAfter(after);
        record.setRefType("meal_plan");
        record.setRefId(plan.getId());
        verify(logs.insert(record));
        log.info("inventory_change userId={} planId={} inventoryId={} type=CONSUME delta={} remaining={}",
                lot.getUserId(), plan.getId(), lot.getId(), record.getDelta(), after);
    }

    @Override
    public void delete(Long userId, Long id) {
        var row = find(userId, id, true);
        if ("done".equals(row.getStatus()) || "cooking".equals(row.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "烹饪中或已完成的记录不能删除");
        }
        verify(plans.deleteById(id));
    }

    @Override
    public List<MealPlanVO> week(Long userId, WeekPlanDTO input) {
        lockOwner(userId);
        var start = input.startDate();
        var end = start.plusDays(6);
        var existing = list(userId, start, end);
        var menu = recommendations.weeklyMenu(userId, input);
        var frequency = new HashMap<Long, Integer>();
        int servings = input.preferences() != null && input.preferences().servings() != null
                ? input.preferences().servings() : 1;
        for (int day = 0; day < 7; day++) {
            var date = start.plusDays(day);
            var occupied = new HashSet<String>();
            var todaysDishes = new HashSet<Long>();
            for (var view : existing) {
                var row = view.plan();
                if (date.equals(row.getPlanDate())) {
                    occupied.add(row.getMealSlot());
                    todaysDishes.add(row.getRecipeId());
                    frequency.merge(row.getRecipeId(), 1, Integer::sum);
                }
            }
            for (var slot : SLOTS.subList(0, 3)) {
                if (!occupied.contains(slot)) {
                    var choice = choose(menu.getOrDefault(date, List.of()), slot, todaysDishes, frequency);
                    insert(userId, date, slot, choice, servings, null);
                    todaysDishes.add(choice.getId());
                    frequency.merge(choice.getId(), 1, Integer::sum);
                }
            }
        }
        return list(userId, start, end);
    }

    private Recipe choose(List<Recipe> ranked, String slot, Set<Long> today, Map<Long, Integer> frequency) {
        return ranked.stream().filter(recipe -> recipe.getMealType() == null || slot.equals(recipe.getMealType())
                        || MEALS.get(slot).equals(recipe.getMealType()))
                .min(Comparator.comparing((Recipe recipe) -> today.contains(recipe.getId()))
                        .thenComparingInt(recipe -> frequency.getOrDefault(recipe.getId(), 0)))
                .orElseThrow(() -> new BizException(ErrorCode.CONFLICT,
                        "暂无符合偏好和设备条件的" + MEALS.get(slot) + "，请调整条件后再试"));
    }

    private void lockOwner(Long userId) {
        if (owners.lock(userId) == null) {
            throw new BizException(ErrorCode.UNAUTHENTICATED);
        }
    }

    private void verify(int changed) {
        if (changed != 1) {
            throw new BizException(ErrorCode.CONFLICT);
        }
    }
}
