package com.mealwise.module.family;

import com.mealwise.common.result.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/household")
@RequiredArgsConstructor
public class HouseholdController {
    private final HouseholdService service;
    public record CreateDTO(@NotBlank @Size(max = 32) String name) {}
    public record JoinDTO(@NotBlank @Pattern(regexp = "[a-fA-F0-9]{16}") String code) {}

    @GetMapping
    public R<HouseholdService.Household> current(@AuthenticationPrincipal Long userId) {
        return R.ok(service.current(userId));
    }

    @PostMapping
    public R<HouseholdService.Household> create(@AuthenticationPrincipal Long userId, @Valid @RequestBody CreateDTO input) {
        return R.ok(service.create(userId, input.name()));
    }

    @PostMapping("/invite")
    public R<HouseholdService.Invite> invite(@AuthenticationPrincipal Long userId) {
        return R.ok(service.invite(userId));
    }

    @PostMapping("/join")
    public R<HouseholdService.Household> join(@AuthenticationPrincipal Long userId, @Valid @RequestBody JoinDTO input) {
        return R.ok(service.join(userId, input.code()));
    }

    @DeleteMapping
    public R<Map<String, Object>> leave(@AuthenticationPrincipal Long userId) {
        service.leave(userId);
        return R.ok(Map.of());
    }

    @DeleteMapping("/members/{memberId}")
    public R<Map<String, Object>> remove(@AuthenticationPrincipal Long userId, @PathVariable Long memberId) {
        service.remove(userId, memberId);
        return R.ok(Map.of());
    }
}
