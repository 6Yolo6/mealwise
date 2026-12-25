package com.mealwise.module.purchase;

import com.mealwise.common.result.R;
import com.mealwise.entity.Inventory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.Map;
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

@RestController
@RequestMapping("/api/v1/purchase-lists")
@RequiredArgsConstructor
public class PurchaseListController {
    private final PurchaseListService service;
    private final MarketGateway markets;

    @GetMapping
    public R<List<PurchaseListVO>> lists(@AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "active") @Pattern(regexp = "active|done|archived") String status) {
        return R.ok(service.lists(userId, status));
    }

    @PostMapping
    public R<PurchaseListVO> create(@AuthenticationPrincipal Long userId,
                                    @RequestBody(required = false) @Valid PurchaseDTO.ListInfo info) {
        return R.ok(service.create(userId, info));
    }

    @PutMapping("/{listId}")
    public R<PurchaseListVO> rename(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long listId,
                                    @RequestBody @Valid PurchaseDTO.ListInfo info) {
        return R.ok(service.rename(userId, listId, info));
    }

    @DeleteMapping("/{listId}")
    public R<Map<String, Object>> delete(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long listId) {
        service.delete(userId, listId);
        return R.ok(Map.of());
    }

    @PostMapping("/{listId}/items")
    public R<PurchaseListVO.Item> addItem(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long listId,
                                          @RequestBody @Valid PurchaseDTO.AddItem item) {
        return R.ok(service.addItem(userId, listId, item));
    }

    @PutMapping("/{listId}/items/{itemId}")
    public R<PurchaseListVO.Item> editItem(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long listId,
            @PathVariable @Positive Long itemId, @RequestBody @Valid PurchaseDTO.EditItem item) {
        return R.ok(service.editItem(userId, listId, itemId, item));
    }

    @DeleteMapping("/{listId}/items/{itemId}")
    public R<Map<String, Object>> deleteItem(@AuthenticationPrincipal Long userId,
            @PathVariable @Positive Long listId, @PathVariable @Positive Long itemId) {
        service.deleteItem(userId, listId, itemId);
        return R.ok(Map.of());
    }

    @PostMapping("/from-recommend")
    public R<PurchaseListVO> fromRecommendations(@AuthenticationPrincipal Long userId,
                                                  @RequestBody @Valid PurchaseDTO.Recipes input) {
        return R.ok(service.fromRecommendations(userId, input));
    }

    @PostMapping("/{listId}/import-to-inventory")
    public R<List<Inventory>> importToInventory(@AuthenticationPrincipal Long userId,
                                                @PathVariable @Positive Long listId) {
        return R.ok(service.importToInventory(userId, listId));
    }

    @GetMapping("/markets")
    public R<List<MarketGateway.Channel>> markets() {
        return R.ok(markets.channels());
    }

    @PostMapping("/{listId}/markets/{provider}/preview")
    public R<MarketGateway.Preview> preview(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long listId,
            @PathVariable @Pattern(regexp = "dingdong|meituan") String provider) {
        return R.ok(markets.preview(provider, service.pendingItems(userId, listId)));
    }
}
