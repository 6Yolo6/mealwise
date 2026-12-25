package com.mealwise.module.auth;

import com.mealwise.common.result.R;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev & !prod")
@RequiredArgsConstructor
public class DevLoginController {
    private final LoginService service;

    @PostMapping("/api/v1/auth/dev-login")
    public R<LoginService.LoginResult> login() {
        return R.ok(service.development());
    }
}
