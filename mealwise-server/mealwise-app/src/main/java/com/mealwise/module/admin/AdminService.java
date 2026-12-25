package com.mealwise.module.admin;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.module.analytics.AnalyticsMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminService {
    private final AnalyticsMapper analytics;
    private final ObjectMapper json;
    private final Clock clock;

    public record AdminUserVO(
            Long userId,
            String nickname,
            String avatarUrl,
            boolean wechatLinked,
            String openidMasked,
            LocalDateTime createdAt,
            LocalDateTime lastLoginAt,
            String dietType,
            Integer spicyLevel,
            List<String> flavorTags,
            Integer timeBudgetMin,
            long applianceCount,
            long inventoryCount,
            long mealsCookedCount
    ) {}

    public record AdminUserPageVO(
            List<AdminUserVO> records,
            long total,
            int page,
            int size
    ) {}

    public record WastePoint(String month, long addedLots, long consumedLots, long expiredLots, BigDecimal wasteRate) {}
    public record DayCountPoint(String date, long count) {}

    public record DashboardVO(
            long totalUsers,
            long activeUsers30d,
            long totalRecognitions,
            long totalRecipes,
            long totalFoodItems,
            long recommendViews,
            long recommendClicks,
            BigDecimal recommendCtr,
            List<WastePoint> wasteTrend,
            List<DayCountPoint> recognitionTrend
    ) {}

    public AdminUserPageVO users(String keyword, int page, int size) {
        String q = StringUtils.hasText(keyword) ? keyword.strip() : null;
        int offset = Math.max(0, (page - 1) * size);
        var rows = analytics.adminUsers(q, size, offset);
        long total = analytics.countAdminUsers(q);
        var records = rows.stream().map(row -> new AdminUserVO(
                row.userId(),
                row.nickname(),
                row.avatarUrl(),
                row.wechatLinked(),
                row.wechatLinked() ? "wx_***" : "dev_local",
                row.createdAt(),
                row.lastLoginAt(),
                row.dietType(),
                row.spicyLevel(),
                parseTags(row.flavorTagsJson()),
                row.timeBudgetMin(),
                row.applianceCount(),
                row.inventoryCount(),
                row.mealsCookedCount()
        )).toList();
        return new AdminUserPageVO(records, total, page, size);
    }

    public DashboardVO dashboard(int months) {
        int window = Math.max(1, Math.min(12, months));
        LocalDate today = LocalDate.now(clock);
        LocalDateTime activeSince = today.minusDays(29).atStartOfDay();
        long totalUsers = analytics.totalUsers();
        long activeUsers = analytics.activeUsersSince(activeSince);
        long totalRecognitions = analytics.totalRecognitions();
        long totalRecipes = analytics.totalRecipes();
        long totalFoods = analytics.totalFoodItems();
        long views = analytics.countEvents("recommend_view");
        long clicks = analytics.countEvents("recommend_click");
        BigDecimal ctr = views == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(clicks * 100.0 / views).setScale(1, RoundingMode.HALF_UP);

        YearMonth currentMonth = YearMonth.from(today);
        YearMonth startMonth = currentMonth.minusMonths(window - 1L);
        var wasteRows = analytics.monthlyWaste(startMonth.atDay(1).atStartOfDay());
        Map<String, AnalyticsMapper.MonthWasteRow> wasteByMonth = new LinkedHashMap<>();
        for (var row : wasteRows) {
            wasteByMonth.put(row.month(), row);
        }
        List<WastePoint> wasteTrend = new ArrayList<>(window);
        for (int idx = 0; idx < window; idx++) {
            String ym = startMonth.plusMonths(idx).toString();
            var row = wasteByMonth.get(ym);
            long added = row == null ? 0 : row.addedLots();
            long consumed = row == null ? 0 : row.consumedLots();
            long expired = row == null ? 0 : row.expiredLots();
            long handled = consumed + expired;
            BigDecimal rate = handled == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(expired * 100.0 / handled).setScale(1, RoundingMode.HALF_UP);
            wasteTrend.add(new WastePoint(ym, added, consumed, expired, rate));
        }

        LocalDate recStart = today.minusDays(6);
        var recRows = analytics.dailyRecognitions(recStart.atStartOfDay());
        Map<String, Long> recByDay = new LinkedHashMap<>();
        for (var row : recRows) {
            recByDay.put(row.day(), row.count());
        }
        List<DayCountPoint> recTrend = new ArrayList<>(7);
        for (LocalDate d = recStart; !d.isAfter(today); d = d.plusDays(1)) {
            String key = d.toString();
            recTrend.add(new DayCountPoint(key, recByDay.getOrDefault(key, 0L)));
        }

        return new DashboardVO(totalUsers, activeUsers, totalRecognitions, totalRecipes, totalFoods,
                views, clicks, ctr, wasteTrend, recTrend);
    }

    private List<String> parseTags(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        try {
            return json.readValue(raw, new TypeReference<>() {});
        } catch (Exception ignored) {
            return List.of();
        }
    }
}
