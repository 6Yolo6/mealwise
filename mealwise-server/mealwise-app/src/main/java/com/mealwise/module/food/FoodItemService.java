package com.mealwise.module.food;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.entity.FoodItem;

public interface FoodItemService {
    Page<FoodItem> search(String keyword, String category, int page, int size);

    FoodItem detail(Long id);

    FoodItem create(FoodItemDTO dto);

    FoodItem update(Long id, FoodItemDTO dto);

    void delete(Long id);
}
