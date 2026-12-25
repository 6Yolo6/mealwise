package com.mealwise.module.inventory;

import com.mealwise.module.inventory.query.InventoryQueryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

@Component
@RequiredArgsConstructor
public class InventoryStatusJob {
    private final InventoryQueryMapper queries;
    private final Clock clock;

    @Scheduled(cron = "0 30 0 * * *", zone = "Asia/Shanghai")
    @Transactional(rollbackFor = Exception.class)
    public void refreshStatuses() {
        LocalDate today = LocalDate.now(clock);
        queries.refreshStatuses(today, today.plusDays(InventoryServiceImpl.EXPIRING_DAYS));
    }
}
