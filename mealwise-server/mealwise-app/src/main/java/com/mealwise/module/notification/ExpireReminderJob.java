package com.mealwise.module.notification;

import static java.util.stream.Collectors.toSet;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.entity.Leftover;
import com.mealwise.mapper.LeftoverMapper;
import com.mealwise.module.auth.WechatClient;
import com.mealwise.module.auth.WechatSettings;
import com.mealwise.module.inventory.InventoryService;
import com.mealwise.module.inventory.InventoryVO;
import com.mealwise.module.recommend.RecommendResultVO;
import com.mealwise.module.recommend.RecommendService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExpireReminderJob {
    private final Clock clock;
    private final WechatSettings settings;
    private final WechatClient wechat;
    private final ReminderMapper reminders;
    private final ReminderService service;
    private final InventoryService inventory;
    private final LeftoverMapper leftovers;
    private final RecommendService recommendations;

    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Shanghai")
    public void run() {
        if (!settings.reminderConfigured()) {
            return;
        }
        var today = LocalDate.now(clock);
        long afterId = 0;
        while (true) {
            var recipients = reminders.subscribers(settings.templateId(), afterId);
            if (recipients.isEmpty()) {
                return;
            }
            for (var recipient : recipients) {
                try {
                    notify(recipient, today);
                } catch (RuntimeException failure) {
                    log.warn("reminder processing failed userId={} cause={}", recipient.userId(), failure.getClass().getSimpleName());
                }
            }
            afterId = recipients.getLast().userId();
        }
    }

    private void notify(ReminderMapper.Recipient recipient, LocalDate today) {
        Long userId = recipient.userId();
        var food = inventory.expiring(userId, 2);
        long remaining = leftovers.selectCount(Wrappers.<Leftover>lambdaQuery().eq(Leftover::getUserId, userId)
                .eq(Leftover::getStatus, "active").lt(Leftover::getCreatedAt, today.atStartOfDay())
                .and(valid -> valid.isNull(Leftover::getExpireDate).or().ge(Leftover::getExpireDate, today)));
        if (food.isEmpty() && remaining == 0) {
            return;
        }
        var items = new ArrayList<String>();
        if (remaining > 0) {
            items.add(remaining + "份剩菜");
        }
        food.stream().map(InventoryVO::getFoodName).distinct().limit(6).forEach(items::add);
        String summary = String.join("、", items);
        var recipe = suggest(userId, food);
        if (reminders.claim(userId, settings.templateId(), today, summary, recipe == null ? null : recipe.recipeId()) != 1) {
            return;
        }
        String advice = recipe != null ? "今天试试" + recipe.recipeName() : "记得优先吃掉哦";
        int code;
        try {
            code = wechat.sendReminder(recipient.openid(), summary, advice);
        } catch (RuntimeException failure) {
            code = -1;
        }
        service.finish(userId, today, code);
        log.info("reminder delivered userId={} resultCode={}", userId, code);
    }

    private RecommendResultVO suggest(Long userId, List<InventoryVO> food) {
        try {
            var forced = food.stream().map(InventoryVO::getFoodId).filter(java.util.Objects::nonNull).collect(toSet());
            return recommendations.recommendForReminder(userId, forced).stream().findFirst().orElse(null);
        } catch (RuntimeException failure) {
            log.warn("reminder suggestion unavailable userId={}", userId);
            return null;
        }
    }
}
