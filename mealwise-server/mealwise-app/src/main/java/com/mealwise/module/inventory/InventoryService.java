package com.mealwise.module.inventory;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.InventoryLog;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public interface InventoryService {
    InventoryOverview overview(Long userId);

    Page<InventoryVO> list(Long userId, Integer status, String category, String keyword, int page, int size);

    List<Inventory> addBatch(Long userId, @NotEmpty @Size(max = 100) List<@NotNull @Valid InventoryAddDTO> items);

    List<Inventory> addFromPurchase(Long userId, @NotEmpty @Size(max = 100) List<@NotNull @Valid InventoryAddDTO> items,
                                    @NotEmpty List<@NotNull Long> purchaseItemIds);

    List<Inventory> addFromRecognition(Long userId, Long logId,
                                       @NotEmpty @Size(max = 100) List<@NotNull @Valid InventoryAddDTO> items);

    Inventory update(Long userId, Long id, InventoryUpdateDTO item);

    void delete(Long userId, Long id);

    void deleteBatch(Long userId, @NotEmpty @Size(max = 100) List<@NotNull Long> ids);

    List<InventoryVO> expiring(Long userId, int days);

    Page<InventoryLog> logs(Long userId, Long inventoryId, int page, int size);
}
