package com.mealwise.module.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public record WechatSettings(
        @Value("${WX_APP_ID:}") String appId,
        @Value("${WX_APP_SECRET:}") String appSecret,
        @Value("${WX_EXPIRE_TEMPLATE_ID:}") String templateId,
        @Value("${WX_EXPIRE_ITEM_FIELD:thing1}") String itemField,
        @Value("${WX_EXPIRE_ADVICE_FIELD:thing2}") String adviceField) {

    public boolean loginConfigured() {
        return !appId.isBlank() && !appSecret.isBlank();
    }

    public boolean reminderConfigured() {
        return loginConfigured() && !templateId.isBlank() && templateId.length() <= 128
                && itemField.matches("thing[1-9][0-9]*") && adviceField.matches("thing[1-9][0-9]*")
                && !itemField.equals(adviceField);
    }

    @Override
    public String toString() {
        return "WechatSettings[loginConfigured=" + loginConfigured() + ", reminderConfigured=" + reminderConfigured() + "]";
    }
}
