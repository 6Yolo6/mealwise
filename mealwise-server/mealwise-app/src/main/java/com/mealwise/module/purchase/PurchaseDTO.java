package com.mealwise.module.purchase;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

public final class PurchaseDTO {
    private PurchaseDTO() {}

    public record ListInfo(@Size(max = 128) String title, LocalDate targetDate) {}

    public record Recipes(@NotEmpty @Size(max = 20) List<@NotNull @Positive Long> recipeIds,
                          @Positive @Max(20) Integer servings) {}

    public record AddItem(@NotNull @Positive Long foodId,
                          @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal quantity,
                          @NotBlank @Size(max = 16) String unit,
                          @PositiveOrZero @Digits(integer = 6, fraction = 2) BigDecimal estPrice,
                          @PositiveOrZero @Digits(integer = 6, fraction = 2) BigDecimal actualPrice,
                          @Size(max = 256) String note) {}

    @Getter
    @Setter
    public static class EditItem {
        @Positive @Digits(integer = 8, fraction = 2)
        private BigDecimal quantity;
        @Pattern(regexp = ".*\\S.*") @Size(max = 16)
        private String unit;
        @PositiveOrZero @Digits(integer = 6, fraction = 2)
        private BigDecimal estPrice;
        @PositiveOrZero @Digits(integer = 6, fraction = 2)
        private BigDecimal actualPrice;
        @Size(max = 256)
        private String note;
        @Setter(AccessLevel.NONE)
        private Integer isChecked;
        @JsonIgnore @Setter(AccessLevel.NONE)
        private boolean estimatePresent;
        @JsonIgnore @Setter(AccessLevel.NONE)
        private boolean actualPresent;

        public void setEstPrice(BigDecimal value) {
            estimatePresent = true;
            estPrice = value;
        }

        public void setActualPrice(BigDecimal value) {
            actualPresent = true;
            actualPrice = value;
        }

        @JsonSetter("isChecked")
        public void setChecked(JsonNode value) {
            if (value != null && value.isBoolean()) {
                isChecked = value.booleanValue() ? 1 : 0;
            } else if (value != null && value.isInt() && (value.intValue() == 0 || value.intValue() == 1)) {
                isChecked = value.intValue();
            } else {
                throw new IllegalArgumentException("已购状态无效");
            }
        }
    }
}
