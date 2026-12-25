package com.mealwise.module.notification;

import com.mealwise.common.result.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/user/expiry-reminder")
@RequiredArgsConstructor
public class ReminderController {
    private final ReminderService service;

    public record SubscriptionDTO(@NotNull Boolean enabled, @Size(max = 128) String templateId) {}

    @GetMapping
    public R<ReminderService.SubscriptionVO> subscription(@AuthenticationPrincipal Long userId) {
        return R.ok(service.subscription(userId));
    }

    @PutMapping
    public R<ReminderService.SubscriptionVO> update(@AuthenticationPrincipal Long userId,
                                                    @Valid @RequestBody SubscriptionDTO input) {
        return R.ok(service.update(userId, input.enabled(), input.templateId()));
    }
}
