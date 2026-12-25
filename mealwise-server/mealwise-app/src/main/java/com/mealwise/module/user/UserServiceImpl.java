package com.mealwise.module.user;

import static java.util.Objects.requireNonNullElse;
import static java.util.stream.Collectors.toMap;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.InventoryLog;
import com.mealwise.entity.MealPlan;
import com.mealwise.entity.UserAppliance;
import com.mealwise.entity.UserPreference;
import com.mealwise.mapper.FoodItemMapper;
import com.mealwise.mapper.InventoryLogMapper;
import com.mealwise.mapper.InventoryMapper;
import com.mealwise.mapper.MealPlanMapper;
import com.mealwise.mapper.UserApplianceMapper;
import com.mealwise.mapper.UserPreferenceMapper;
import com.mealwise.module.family.HouseholdService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, rollbackFor = Exception.class)
public class UserServiceImpl implements UserService {
    private final AccountMapper accounts;
    private final UserPreferenceMapper preferences;
    private final UserApplianceMapper appliances;
    private final FoodItemMapper foods;
    private final InventoryMapper inventory;
    private final InventoryLogMapper logs;
    private final MealPlanMapper meals;
    private final HouseholdService households;
    private final Clock clock;

    @Override
    public UserProfileVO profile(Long userId) {
        var profile = accounts.profile(userId);
        if (profile == null) {
            throw new BizException(ErrorCode.UNAUTHENTICATED);
        }
        return profile;
    }

    @Override
    public StatsVO stats(Long userId, String month) {
        var owner = households.inventoryOwner(userId);
        var period = month == null ? YearMonth.now(clock) : YearMonth.parse(month);
        var start = period.atDay(1).atStartOfDay();
        var end = start.plusMonths(1);
        long lots = inventory.selectCount(Wrappers.<Inventory>lambdaQuery().eq(Inventory::getUserId, owner)
                .gt(Inventory::getQuantity, 0).and(query -> query.isNull(Inventory::getExpireDate)
                        .or().ge(Inventory::getExpireDate, LocalDate.now(clock))));
        long cooked = meals.selectCount(Wrappers.<MealPlan>lambdaQuery().eq(MealPlan::getUserId, userId)
                .eq(MealPlan::getStatus, "done").ge(MealPlan::getFinishedAt, start).lt(MealPlan::getFinishedAt, end));
        long expired = logs.selectCount(Wrappers.<InventoryLog>lambdaQuery().eq(InventoryLog::getUserId, owner)
                .eq(InventoryLog::getChangeType, "EXPIRE").ge(InventoryLog::getCreatedAt, start).lt(InventoryLog::getCreatedAt, end));
        return new StatsVO(period.toString(), lots, cooked, expired);
    }

    @Override
    public UserPreferenceVO preference(Long userId) {
        return view(load(userId), false);
    }

    private UserPreference load(Long userId) {
        UserPreference current = preferences.selectOne(Wrappers.<UserPreference>lambdaQuery().eq(UserPreference::getUserId, userId));
        if (current == null) {
            current = new UserPreference();
            current.setUserId(userId);
        }
        current.setSpicyLevel(requireNonNullElse(current.getSpicyLevel(), 2));
        current.setDietType(requireNonNullElse(current.getDietType(), "normal"));
        current.setAllergyIds(requireNonNullElse(current.getAllergyIds(), List.of()));
        current.setDislikeIds(requireNonNullElse(current.getDislikeIds(), List.of()));
        current.setFlavorTags(requireNonNullElse(current.getFlavorTags(), List.of()));
        current.setTimeBudgetMin(requireNonNullElse(current.getTimeBudgetMin(), 30));
        current.setTimeBudgetWeekend(requireNonNullElse(current.getTimeBudgetWeekend(), 60));
        return current;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserPreferenceVO updatePreference(Long userId, UserPreferenceDTO input) {
        lock(userId);
        UserPreference value = load(userId);
        value.setSpicyLevel(requireNonNullElse(input.spicyLevel(), value.getSpicyLevel()));
        value.setDietType(requireNonNullElse(input.dietType(), value.getDietType()));
        value.setAllergyIds(requireNonNullElse(input.allergyIds(), value.getAllergyIds()).stream().distinct().toList());
        value.setDislikeIds(requireNonNullElse(input.dislikeIds(), value.getDislikeIds()).stream().distinct().toList());
        value.setFlavorTags(requireNonNullElse(input.flavorTags(), value.getFlavorTags()).stream().map(String::strip).distinct().toList());
        value.setTimeBudgetMin(requireNonNullElse(input.timeBudgetMin(), value.getTimeBudgetMin()));
        value.setTimeBudgetWeekend(requireNonNullElse(input.timeBudgetWeekend(), value.getTimeBudgetWeekend()));
        var result = view(value, true);
        if (value.getId() == null) {
            preferences.insert(value);
        } else {
            preferences.updateById(value);
        }
        return result;
    }

    private UserPreferenceVO view(UserPreference value, boolean validate) {
        var ids = new HashSet<>(value.getAllergyIds());
        ids.addAll(value.getDislikeIds());
        Map<Long, String> names = ids.isEmpty() ? Map.of() : foods.selectList(Wrappers.<FoodItem>lambdaQuery()
                .select(FoodItem::getId, FoodItem::getName).in(FoodItem::getId, ids)).stream()
                .collect(toMap(FoodItem::getId, FoodItem::getName));
        if (validate && names.size() != ids.size()) {
            throw new BizException(ErrorCode.FOOD_NOT_FOUND, "有食材不在词典中，请移除后重新选择");
        }
        return new UserPreferenceVO(value.getUserId(), value.getSpicyLevel(), value.getDietType(), value.getAllergyIds(),
                value.getDislikeIds(), value.getFlavorTags(), value.getTimeBudgetMin(), value.getTimeBudgetWeekend(), names);
    }

    @Override
    public List<UserAppliance> appliances(Long userId) {
        return appliances.selectList(Wrappers.<UserAppliance>lambdaQuery().eq(UserAppliance::getUserId, userId)
                .orderByAsc(UserAppliance::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserAppliance addAppliance(Long userId, ApplianceDTO input) {
        lock(userId);
        String name = switch (input.appliance().strip()) {
            case "空气炸锅" -> "气炸锅";
            case "电饭煲" -> "电饭锅";
            default -> input.appliance().strip();
        };
        String brand = optional(input.brand());
        String model = optional(input.model());
        if (accounts.restoreAppliance(userId, name, brand, model) == 0) {
            var value = new UserAppliance();
            value.setUserId(userId);
            value.setAppliance(name);
            value.setBrand(brand);
            value.setModel(model);
            try {
                appliances.insert(value);
            } catch (DuplicateKeyException duplicate) {
                throw new BizException(ErrorCode.CONFLICT, "这台设备已经添加过了");
            }
        }
        return appliances.selectOne(Wrappers.<UserAppliance>lambdaQuery()
                .eq(UserAppliance::getUserId, userId).eq(UserAppliance::getAppliance, name));
    }

    private String optional(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private void lock(Long userId) {
        if (!Objects.equals(userId, accounts.lock(userId))) {
            throw new BizException(ErrorCode.UNAUTHENTICATED);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAppliance(Long userId, Long id) {
        if (appliances.delete(Wrappers.<UserAppliance>lambdaQuery().eq(UserAppliance::getId, id)
                .eq(UserAppliance::getUserId, userId)) != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "这台设备已经移除");
        }
    }
}
