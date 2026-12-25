package com.mealwise.module.user;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UserPreferenceDTO(
        @Min(0) @Max(3) Integer spicyLevel,
        @Pattern(regexp = "normal|vegetarian|vegan|halal") String dietType,
        @Size(max = 100) List<@NotNull @Positive Long> allergyIds,
        @Size(max = 100) List<@NotNull @Positive Long> dislikeIds,
        @Size(max = 20) List<@NotBlank @Size(max = 32) String> flavorTags,
        @Min(1) @Max(1440) Integer timeBudgetMin,
        @Min(1) @Max(1440) Integer timeBudgetWeekend) {}
