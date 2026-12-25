package com.mealwise.module.notification;

import java.time.LocalDate;

public interface ReminderService {
    record SubscriptionVO(boolean configured, boolean enabled, String templateId) {}

    SubscriptionVO subscription(Long userId);

    SubscriptionVO update(Long userId, boolean enabled, String templateId);

    void finish(Long userId, LocalDate date, int responseCode);
}
