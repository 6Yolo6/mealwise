package com.mealwise.module.analytics;

import com.mealwise.common.result.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
public class EventController {
    private final AnalyticsMapper analytics;

    public record EventDTO(
            @NotBlank @Pattern(regexp = "recommend_view|recommend_click") String type,
            @Positive Long recipeId
    ) {}

    @PostMapping
    public R<Map<String, Object>> track(@AuthenticationPrincipal Long userId, @Valid @RequestBody EventDTO input) {
        analytics.insertEvent(userId, input.type(), input.recipeId());
        return R.ok(Map.of("recorded", true));
    }
}
