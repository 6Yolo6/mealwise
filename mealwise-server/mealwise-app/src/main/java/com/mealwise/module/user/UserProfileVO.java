package com.mealwise.module.user;

public record UserProfileVO(Long userId, String nickname, String avatarUrl, boolean wechatLinked) {}
