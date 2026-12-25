package com.mealwise.module.recipe;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record RecipeDTO(
        @NotBlank @Size(max = 128) String name,
        @Size(max = 512) String description,
        @Size(max = 32) String cuisineType,
        @Size(max = 32) String mealType,
        @Min(1) @Max(600) Integer cookingTime,
        @Min(1) @Max(5) Integer difficulty,
        @Min(1) @Max(20) Integer servings,
        @Size(max = 20) List<@NotBlank @Size(max = 32) String> tags,
        @Size(max = 10) List<@NotBlank @Size(max = 64) String> applianceRequired,
        @Size(max = 512) String coverImg,
        @DecimalMin("0") BigDecimal calorieTotal,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid IngredientInput> ingredients,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid StepInput> steps
) {
    public record IngredientInput(
            @NotNull @Positive Long foodId,
            @NotNull @DecimalMin("0.01") BigDecimal quantity,
            @NotBlank @Size(max = 16) String unit,
            Boolean isOptional,
            List<@Positive Long> substituteIds,
            @Size(max = 128) String note
    ) {}

    public record StepInput(
            @Positive Integer stepNo,
            @NotBlank @Size(max = 1024) String description,
            @Size(max = 512) String imgUrl,
            @Min(0) @Max(36000) Integer durationSec
    ) {}
}
