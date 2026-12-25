package com.mealwise.module.auth;

import com.mealwise.common.result.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class WechatLoginController {
    private final WechatClient wechat;
    private final LoginService service;

    public record LoginDTO(@NotBlank @Size(max = 256) String code) {}

    @PostMapping("/api/v1/auth/wx-login")
    public R<LoginService.LoginResult> login(@Valid @RequestBody LoginDTO request) {
        return R.ok(service.wechat(wechat.exchange(request.code())));
    }
}
