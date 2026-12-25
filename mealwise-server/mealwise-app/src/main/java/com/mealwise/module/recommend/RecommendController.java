package com.mealwise.module.recommend;

import com.mealwise.common.result.R;
import com.mealwise.module.mealplan.MealPlanService;
import com.mealwise.module.mealplan.MealPlanVO;
import com.mealwise.module.mealplan.WeekPlanDTO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recommend")
@RequiredArgsConstructor
public class RecommendController {
    private final RecommendService recommendService;
    private final MealPlanService plans;

    @GetMapping
    public R<List<RecommendResultVO>> recommend(@AuthenticationPrincipal Long userId,
                                                 @Valid @ModelAttribute RecommendQueryDTO query) {
        return R.ok(recommendService.recommend(userId, query));
    }

    @PostMapping("/week-plan")
    public R<List<MealPlanVO>> week(@AuthenticationPrincipal Long userId, @Valid @RequestBody WeekPlanDTO input) {
        return R.ok(plans.week(userId, input));
    }
}
