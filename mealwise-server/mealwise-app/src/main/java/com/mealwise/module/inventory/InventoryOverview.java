package com.mealwise.module.inventory;

import java.util.List;
import lombok.Data;

@Data
public class InventoryOverview {
    private long available;
    private long expiring;
    private long expired;
    private List<InventoryVO> items;
}
