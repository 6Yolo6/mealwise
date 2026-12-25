package com.mealwise.module.leftover;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.Leftover;
import com.mealwise.mapper.LeftoverMapper;
import com.mealwise.module.recipe.RecipeService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class LeftoverServiceImpl implements LeftoverService {
    private final LeftoverMapper leftovers;
    private final RecipeService recipes;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<LeftoverVO> list(Long userId, String status) {
        var rows = leftovers.selectList(Wrappers.<Leftover>lambdaQuery()
                .eq(Leftover::getUserId, userId).eq(Leftover::getStatus, status).orderByDesc(Leftover::getId));
        if ("active".equals(status)) {
            rows.sort(Comparator.comparing(Leftover::getExpireDate, Comparator.nullsLast(Comparator.naturalOrder())));
        }
        var names = recipes.visible(userId, rows.stream().map(Leftover::getRecipeId).distinct().toList());
        return rows.stream().map(row -> {
            var recipe = names.get(row.getRecipeId());
            return new LeftoverVO(row, recipe == null ? "已下架菜谱" : recipe.getName(),
                    recipe == null ? null : recipe.getCoverImg());
        }).toList();
    }

    @Override
    public Leftover create(Long userId, LeftoverDTO input, Long mealPlanId) {
        recipes.require(userId, input.recipeId());
        var today = LocalDate.now(clock);
        String storage = Objects.requireNonNullElse(input.storageType(), "fridge");
        var expiry = Objects.requireNonNullElse(input.expireDate(), "fresh".equals(storage) ? today : today.plusDays(1));
        if (expiry.isBefore(today)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "预计吃完日期不能早于今天");
        }
        var row = new Leftover();
        row.setUserId(userId);
        row.setRecipeId(input.recipeId());
        row.setMealPlanId(mealPlanId);
        row.setDescription(input.description().strip());
        row.setQuantityDesc(input.quantityDesc() == null ? null : input.quantityDesc().strip());
        row.setStorageType(storage);
        row.setExpireDate(expiry);
        row.setStatus("active");
        if (leftovers.insert(row) != 1) {
            throw new BizException(ErrorCode.CONFLICT, "记录剩菜失败，请重试");
        }
        return row;
    }

    @Override
    public Leftover resolve(Long userId, Long id, boolean consumed) {
        var row = leftovers.selectOne(Wrappers.<Leftover>lambdaQuery().eq(Leftover::getUserId, userId)
                .eq(Leftover::getId, id).last("FOR UPDATE"));
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        String target = consumed ? "consumed" : "discarded";
        if (target.equals(row.getStatus())) {
            return row;
        }
        if (!"active".equals(row.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "这份剩菜已经处理过了");
        }
        row.setStatus(target);
        if (consumed) {
            row.setConsumedAt(LocalDateTime.now(clock));
        }
        if (leftovers.updateById(row) != 1) {
            throw new BizException(ErrorCode.CONFLICT);
        }
        return row;
    }
}
