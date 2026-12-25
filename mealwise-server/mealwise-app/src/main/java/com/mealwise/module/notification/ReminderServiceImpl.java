package com.mealwise.module.notification;

import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.module.auth.WechatSettings;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class ReminderServiceImpl implements ReminderService {
    private final ReminderMapper reminders;
    private final WechatSettings settings;

    @Override
    public SubscriptionVO subscription(Long userId) {
        boolean configured = settings.reminderConfigured();
        return new SubscriptionVO(configured, configured && settings.templateId().equals(reminders.template(userId)),
                configured ? settings.templateId() : null);
    }

    @Override
    public SubscriptionVO update(Long userId, boolean enabled, String templateId) {
        if (enabled && !settings.reminderConfigured()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "微信订阅消息尚未配置");
        }
        if (enabled && !settings.templateId().equals(templateId)) {
            throw new BizException(ErrorCode.CONFLICT, "订阅模板已变更，请刷新后重试");
        }
        if (reminders.subscribe(userId, enabled ? settings.templateId() : null) == 0) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请先在微信小程序中登录");
        }
        return subscription(userId);
    }

    @Override
    public void finish(Long userId, LocalDate date, int responseCode) {
        boolean sent = responseCode == 0;
        reminders.finish(userId, date, sent ? "SENT" : "FAILED", sent ? null : responseCode);
        if (sent || responseCode == 43101) {
            reminders.consume(userId, settings.templateId());
        }
    }
}
