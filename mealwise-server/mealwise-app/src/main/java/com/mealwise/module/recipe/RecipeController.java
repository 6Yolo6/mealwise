package com.mealwise.module.recipe;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.common.result.R;
import com.mealwise.entity.Recipe;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/recipes")
@RequiredArgsConstructor
public class RecipeController {
    private final RecipeService service;

    @GetMapping
    public R<Page<Recipe>> search(@AuthenticationPrincipal Long userId,
                                  @RequestParam(required = false) @Size(max = 128) String keyword,
                                  @RequestParam(required = false) @Size(max = 32) String mealType,
                                  @RequestParam(required = false) @Size(max = 64) String tag,
                                  @RequestParam(defaultValue = "1") @Positive int page,
                                  @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return R.ok(service.search(userId, keyword, mealType, tag, page, size));
    }

    @GetMapping("/ingredients")
    public R<Map<Long, List<RecipeIngredientVO>>> ingredientsForRecipes(
            @AuthenticationPrincipal Long userId,
            @RequestParam @Size(min = 1, max = 20) List<@NotNull @Positive Long> ids) {
        return R.ok(service.ingredientsForRecipes(userId, ids));
    }

    @GetMapping("/{id}")
    public R<RecipeDetailVO> detail(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id,
                                    @RequestParam(required = false) @Positive @Max(20) Integer servings) {
        return R.ok(service.detail(userId, id, servings));
    }

    @GetMapping("/{id}/ingredients")
    public R<List<RecipeIngredientVO>> ingredients(@AuthenticationPrincipal Long userId,
                                                    @PathVariable @Positive Long id,
                                                    @RequestParam(required = false) @Positive @Max(20) Integer servings) {
        return R.ok(service.prepare(userId, id, servings, false).ingredients());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public R<RecipeDetailVO> create(@AuthenticationPrincipal Long userId, @Valid @RequestBody RecipeDTO dto) {
        return R.ok(service.create(userId, dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public R<RecipeDetailVO> update(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id,
                                    @Valid @RequestBody RecipeDTO dto) {
        return R.ok(service.update(userId, id, dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public R<Map<String, Object>> delete(@PathVariable @Positive Long id) {
        service.delete(id);
        return R.ok(Map.of());
    }
}
