package com.mealwise.module.admin;

import com.mealwise.common.result.R;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {
    private final AdminService admin;

    @GetMapping("/users")
    public R<AdminService.AdminUserPageVO> users(
            @RequestParam(required = false) @Size(max = 64) String keyword,
            @RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return R.ok(admin.users(keyword, page, size));
    }

    @GetMapping("/dashboard")
    public R<AdminService.DashboardVO> dashboard(
            @RequestParam(defaultValue = "6") @Positive @Max(12) int months) {
        return R.ok(admin.dashboard(months));
    }
}
