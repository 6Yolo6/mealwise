package com.mealwise.module.purchase;

import com.mealwise.entity.Inventory;
import java.util.List;

public interface PurchaseListService {
    List<PurchaseListVO> lists(Long userId, String status);
    PurchaseListVO create(Long userId, PurchaseDTO.ListInfo info);
    PurchaseListVO rename(Long userId, Long listId, PurchaseDTO.ListInfo info);
    void delete(Long userId, Long listId);
    PurchaseListVO.Item addItem(Long userId, Long listId, PurchaseDTO.AddItem input);
    PurchaseListVO.Item editItem(Long userId, Long listId, Long itemId, PurchaseDTO.EditItem input);
    void deleteItem(Long userId, Long listId, Long itemId);
    PurchaseListVO fromRecommendations(Long userId, PurchaseDTO.Recipes input);
    List<Inventory> importToInventory(Long userId, Long listId);
    List<MarketGateway.Item> pendingItems(Long userId, Long listId);
}
