package com.mealwise.module.auth;

public interface LoginService {
    record LoginResult(String token, Long userId, boolean isNewUser) {}

    LoginResult wechat(String openid);

    LoginResult development();
}
