package com.mealwise.module.leftover;

import com.mealwise.entity.Leftover;
import java.util.List;

public interface LeftoverService {
    List<LeftoverVO> list(Long userId, String status);

    Leftover create(Long userId, LeftoverDTO input, Long mealPlanId);

    Leftover resolve(Long userId, Long id, boolean consumed);
}
