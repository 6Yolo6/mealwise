package com.mealwise.module.food;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.FoodItem;
import com.mealwise.mapper.FoodItemMapper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, rollbackFor = Exception.class)
public class FoodItemServiceImpl implements FoodItemService {
    private final FoodItemMapper foodItemMapper;

    @Override
    public Page<FoodItem> search(String keyword, String category, int page, int size) {
        var query = Wrappers.<FoodItem>lambdaQuery();
        if (StringUtils.hasText(category)) {
            query.eq(FoodItem::getCategory, category.strip());
        }
        if (StringUtils.hasText(keyword)) {
            query.apply("(LOCATE(LOWER({0}), LOWER(name)) > 0 OR "
                    + "LOCATE(LOWER({0}), LOWER(CAST(aliases AS CHAR))) > 0)", keyword.strip());
        }
        return foodItemMapper.selectPage(new Page<>(page, size), query.orderByAsc(FoodItem::getId));
    }

    @Override
    public FoodItem detail(Long id) {
        FoodItem item = foodItemMapper.selectById(id);
        if (item == null) {
            throw new BizException(ErrorCode.FOOD_NOT_FOUND);
        }
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FoodItem create(FoodItemDTO dto) {
        FoodItem item = new FoodItem();
        apply(item, dto);
        foodItemMapper.insert(item);
        return foodItemMapper.selectById(item.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FoodItem update(Long id, FoodItemDTO dto) {
        FoodItem existing = detail(id);
        apply(existing, dto);
        foodItemMapper.updateById(existing);
        return foodItemMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        detail(id);
        foodItemMapper.deleteById(id);
    }

    private static void apply(FoodItem item, FoodItemDTO dto) {
        String unitDefault = dto.unitDefault().strip();
        var unitSet = new LinkedHashSet<String>();
        unitSet.add(unitDefault);
        if (dto.unitOptions() != null) {
            dto.unitOptions().stream().map(String::strip).filter(StringUtils::hasText).forEach(unitSet::add);
        }
        List<String> aliases = dto.aliases() == null ? List.of() : dto.aliases().stream()
                .map(String::strip).filter(StringUtils::hasText).distinct().toList();
        item.setName(dto.name().strip());
        item.setAliases(aliases);
        item.setCategory(dto.category().strip());
        item.setUnitDefault(unitDefault);
        item.setUnitOptions(new ArrayList<>(unitSet));
        item.setShelfDays(dto.shelfDays());
        item.setFridgeDays(dto.fridgeDays());
        item.setFreezeDays(dto.freezeDays());
        item.setCaloriesPer100g(dto.caloriesPer100g());
        item.setProteinPer100g(dto.proteinPer100g());
        item.setFatPer100g(dto.fatPer100g());
        item.setCarbPer100g(dto.carbPer100g());
        item.setImgUrl(StringUtils.hasText(dto.imgUrl()) ? dto.imgUrl().strip() : null);
    }
}
