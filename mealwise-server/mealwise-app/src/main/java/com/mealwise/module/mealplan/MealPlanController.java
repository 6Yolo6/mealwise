package com.mealwise.module.mealplan;

import com.mealwise.common.result.R;
import com.mealwise.entity.MealPlan;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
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
@RequestMapping("/api/v1/meal-plans")
@RequiredArgsConstructor
public class MealPlanController {
    private final MealPlanService service;

    @GetMapping
    public R<List<MealPlanVO>> list(@AuthenticationPrincipal Long userId,
                                    @RequestParam(required = false) LocalDate startDate,
                                    @RequestParam(required = false) LocalDate endDate) {
        return R.ok(service.list(userId, startDate, endDate));
    }

    @GetMapping("/{id}")
    public R<MealPlan> detail(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id) {
        return R.ok(service.detail(userId, id));
    }

    @PostMapping
    public R<MealPlan> create(@AuthenticationPrincipal Long userId, @Valid @RequestBody MealPlanDTO input) {
        return R.ok(service.create(userId, input));
    }

    @PutMapping("/{id}/status")
    public R<MealPlan> updateStatus(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id,
                                    @Valid @RequestBody MealStatusDTO input) {
        return R.ok(service.updateStatus(userId, id, input));
    }

    @DeleteMapping("/{id}")
    public R<Map<String, Object>> delete(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id) {
        service.delete(userId, id);
        return R.ok(Map.of());
    }
}
