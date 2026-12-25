package com.mealwise.module.user;

import com.mealwise.common.result.R;
import com.mealwise.entity.UserAppliance;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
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
@RequiredArgsConstructor
@RequestMapping("/api/v1/user")
public class UserController {
    private final UserService service;

    @GetMapping("/profile")
    public R<UserProfileVO> profile(@AuthenticationPrincipal Long userId) {
        return R.ok(service.profile(userId));
    }

    @GetMapping("/stats")
    public R<UserService.StatsVO> stats(@AuthenticationPrincipal Long userId,
            @RequestParam(required = false) @Pattern(regexp = "[12]\\d{3}-(0[1-9]|1[0-2])") String month) {
        return R.ok(service.stats(userId, month));
    }

    @GetMapping("/preference")
    public R<UserPreferenceVO> preference(@AuthenticationPrincipal Long userId) {
        return R.ok(service.preference(userId));
    }

    @PutMapping("/preference")
    public R<UserPreferenceVO> updatePreference(@AuthenticationPrincipal Long userId, @Valid @RequestBody UserPreferenceDTO input) {
        return R.ok(service.updatePreference(userId, input));
    }

    @GetMapping("/appliances")
    public R<List<UserAppliance>> appliances(@AuthenticationPrincipal Long userId) {
        return R.ok(service.appliances(userId));
    }

    @PostMapping("/appliances")
    public R<UserAppliance> addAppliance(@AuthenticationPrincipal Long userId, @Valid @RequestBody ApplianceDTO input) {
        return R.ok(service.addAppliance(userId, input));
    }

    @DeleteMapping("/appliances/{id}")
    public R<Map<String, Object>> deleteAppliance(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id) {
        service.deleteAppliance(userId, id);
        return R.ok(Map.of());
    }
}
