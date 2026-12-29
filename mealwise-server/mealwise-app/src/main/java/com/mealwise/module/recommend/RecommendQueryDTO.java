package com.mealwise.module.recommend;

import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

public record RecommendQueryDTO(String mealSlot, @Min(1) @Max(30) Integer topN, Boolean includeNearMatches) {
    public RecommendQueryDTO(String mealSlot, Integer topN) {
        this(mealSlot, topN, false);
    }

    public RecommendQueryDTO {
        mealSlot = mealSlot == null || mealSlot.isBlank() ? "random" : mealSlot;
        topN = topN == null ? 3 : topN;
    }

    String mealType() {
        return switch (mealSlot) {
            case "breakfast" -> "早餐";
            case "lunch" -> "午餐";
            case "dinner" -> "晚餐";
            case "snack" -> "点心";
            case "random" -> null;
            default -> throw new BizException(ErrorCode.INVALID_PARAM, "不支持的餐次");
        };
    }
}
