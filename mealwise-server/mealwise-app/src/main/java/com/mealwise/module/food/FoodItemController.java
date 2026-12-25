package com.mealwise.module.food;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.common.result.R;
import com.mealwise.entity.FoodItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/food-items")
@RequiredArgsConstructor
public class FoodItemController {
    private final FoodItemService service;

    @GetMapping
    public R<Page<FoodItem>> search(@RequestParam(required = false) @Size(max = 64) String keyword,
                                    @RequestParam(required = false) @Size(max = 32) String category,
                                    @RequestParam(defaultValue = "1") @Positive int page,
                                    @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return R.ok(service.search(keyword, category, page, size));
    }

    @GetMapping("/{id}")
    public R<FoodItem> detail(@PathVariable @Positive Long id) {
        return R.ok(service.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public R<FoodItem> create(@Valid @RequestBody FoodItemDTO dto) {
        return R.ok(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public R<FoodItem> update(@PathVariable @Positive Long id, @Valid @RequestBody FoodItemDTO dto) {
        return R.ok(service.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public R<Map<String, Object>> delete(@PathVariable @Positive Long id) {
        service.delete(id);
        return R.ok(Map.of());
    }
}
