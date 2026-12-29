package com.mealwise.module.inventory;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.common.result.R;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.InventoryLog;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {
    private final InventoryService service;

    @GetMapping
    public R<Page<InventoryVO>> list(@AuthenticationPrincipal Long userId,
                                     @RequestParam(required = false) @Positive @Max(5) Integer status,
                                     @RequestParam(required = false) @Size(max = 32) String category,
                                     @RequestParam(required = false) @Size(max = 64) String keyword,
                                     @RequestParam(defaultValue = "1") @Positive int page,
                                     @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return R.ok(service.list(userId, status, category, keyword, page, size));
    }

    @GetMapping("/overview")
    public R<InventoryOverview> overview(@AuthenticationPrincipal Long userId) {
        return R.ok(service.overview(userId));
    }

    @PostMapping
    public R<Inventory> add(@AuthenticationPrincipal Long userId, @Valid @RequestBody InventoryAddDTO item) {
        return R.ok(service.addBatch(userId, List.of(item)).getFirst());
    }

    @PostMapping("/batch")
    public R<List<Inventory>> addBatch(@AuthenticationPrincipal Long userId,
                                       @RequestBody List<InventoryAddDTO> items) {
        return R.ok(service.addBatch(userId, items));
    }

    @PutMapping("/{id}")
    public R<Inventory> update(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id,
                               @Valid @RequestBody InventoryUpdateDTO item) {
        return R.ok(service.update(userId, id, item));
    }

    @DeleteMapping("/{id}")
    public R<Map<String, Object>> delete(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id) {
        service.delete(userId, id);
        return R.ok(Map.of());
    }

    @GetMapping("/expiring")
    public R<List<InventoryVO>> expiring(@AuthenticationPrincipal Long userId,
                                          @RequestParam(defaultValue = "2") @PositiveOrZero @Max(3650) int days) {
        return R.ok(service.expiring(userId, days));
    }

    @PostMapping("/batch-delete")
    public R<Map<String, Object>> deleteBatch(@AuthenticationPrincipal Long userId, @RequestBody List<Long> ids) {
        service.deleteBatch(userId, ids);
        return R.ok(Map.of());
    }

    @GetMapping("/logs")
    public R<Page<InventoryLog>> logs(@AuthenticationPrincipal Long userId,
                                      @RequestParam(required = false) @Positive Long inventoryId,
                                      @RequestParam(defaultValue = "1") @Positive int page,
                                      @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return R.ok(service.logs(userId, inventoryId, page, size));
    }
}
