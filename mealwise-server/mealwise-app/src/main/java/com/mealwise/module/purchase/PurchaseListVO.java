package com.mealwise.module.purchase;

import com.mealwise.entity.FoodItem;
import com.mealwise.entity.PurchaseItem;
import com.mealwise.entity.PurchaseList;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;

public record PurchaseListVO(Long id, String title, String status, LocalDate targetDate,
                             BigDecimal totalEstPrice, List<Item> items) {
    static PurchaseListVO from(PurchaseList list, List<Item> items) {
        return new PurchaseListVO(list.getId(), list.getTitle(), list.getStatus(), list.getTargetDate(),
                list.getTotalEstPrice(), items);
    }

    public record Item(Long id, Long listId, Long foodId, String foodName, String category, List<String> unitOptions,
                       BigDecimal quantity, String unit, BigDecimal estPrice, BigDecimal actualPrice,
                       Integer isChecked, String note, String source) {
        static Item from(PurchaseItem item, FoodItem food) {
            var units = new LinkedHashSet<String>();
            if (food != null) {
                units.add(food.getUnitDefault());
                if (food.getUnitOptions() != null) units.addAll(food.getUnitOptions());
            }
            return new Item(item.getId(), item.getListId(), item.getFoodId(),
                    food == null ? "食材已下架" : food.getName(), food == null ? "其他" : food.getCategory(),
                    List.copyOf(units), item.getQuantity(), item.getUnit(), item.getEstPrice(),
                    item.getActualPrice(), item.getIsChecked(), item.getNote(), item.getSource());
        }
    }
}
