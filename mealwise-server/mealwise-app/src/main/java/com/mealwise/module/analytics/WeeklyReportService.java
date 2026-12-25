package com.mealwise.module.analytics;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.module.family.HouseholdService;
import com.mealwise.module.user.AccountMapper;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class WeeklyReportService {
    private static final Color FOREST = new Color(20, 90, 67);
    private static final Color INK = new Color(24, 47, 38);
    private static final Color MUTED = new Color(102, 118, 109);
    private static final Color CREAM = new Color(248, 249, 244);
    private static final Color SOFT_GREEN = new Color(234, 244, 232);
    private static final Color BORDER = new Color(224, 231, 221);
    private static final Map<String, String> SLOT_CN = Map.of(
            "breakfast", "早餐", "lunch", "午餐", "dinner", "晚餐", "snack", "点心");
    private static final Map<String, String> STATUS_CN = Map.of(
            "planned", "待烹饪", "cooking", "烹饪中", "done", "已完成", "skipped", "已跳过");
    private static final List<String> FONT_CANDIDATES = List.of(
            "C:/Windows/Fonts/simhei.ttf",
            "C:/Windows/Fonts/NotoSansSC-VF.ttf",
            "C:/Windows/Fonts/msyh.ttc,0",
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc,0",
            "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc,0",
            "/System/Library/Fonts/PingFang.ttc,0"
    );

    private final NutritionService nutrition;
    private final AnalyticsMapper analytics;
    private final AccountMapper accounts;
    private final HouseholdService households;
    private final Clock clock;

    @Value("${mealwise.report.font-path:}")
    private String configuredFontPath;

    public byte[] generateWeeklyPdf(Long userId, LocalDate startDate) {
        LocalDate start = startDate == null ? LocalDate.now(clock).minusDays(6) : startDate;
        LocalDate end = start.plusDays(6);
        var weekly = nutrition.weekly(userId, end);
        var meals = analytics.weeklyMeals(userId, start, end);
        var ownerId = households.inventoryOwner(userId);
        var invStats = analytics.inventoryPeriodStats(ownerId, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        var profile = accounts.profile(userId);
        String userName = profile == null ? ("用户 #" + userId) : profile.nickname();

        try (var out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 38, 38, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            BaseFont base = loadFont();
            Font titleFont = new Font(base, 18, Font.BOLD, Color.WHITE);
            Font subTitleFont = new Font(base, 10, Font.NORMAL, new Color(220, 238, 224));
            Font sectionFont = new Font(base, 12, Font.BOLD, FOREST);
            Font labelFont = new Font(base, 9, Font.NORMAL, MUTED);
            Font metricFont = new Font(base, 15, Font.BOLD, INK);
            Font headerFont = new Font(base, 9.5f, Font.BOLD, Color.WHITE);
            Font cellFont = new Font(base, 9.5f, Font.NORMAL, INK);

            PdfPTable banner = new PdfPTable(1);
            banner.setWidthPercentage(100);
            PdfPCell bannerCell = new PdfPCell();
            bannerCell.setBackgroundColor(FOREST);
            bannerCell.setBorder(Rectangle.NO_BORDER);
            bannerCell.setPaddingTop(16);
            bannerCell.setPaddingBottom(16);
            bannerCell.setPaddingLeft(18);
            bannerCell.setPaddingRight(18);
            bannerCell.addElement(new Paragraph("Mealwise 智能饮食与冰箱周报", titleFont));
            Paragraph meta = new Paragraph("主理人：" + userName + "    统计周期：" + start + " 至 " + end, subTitleFont);
            meta.setSpacingBefore(4);
            bannerCell.addElement(meta);
            banner.addCell(bannerCell);
            doc.add(banner);

            long totalHandled = invStats.consumedLots() + invStats.expiredLots();
            double wasteRate = totalHandled == 0 ? 0.0 : (invStats.expiredLots() * 100.0 / totalHandled);

            PdfPTable kpi = new PdfPTable(4);
            kpi.setWidthPercentage(100);
            kpi.setSpacingBefore(14);
            kpi.setSpacingAfter(14);
            kpi.addCell(kpiCell("本周完成烹饪", weekly.totalMeals() + " 餐", labelFont, metricFont));
            kpi.addCell(kpiCell("日均摄入热量", weekly.avgDailyCalories() + " kcal", labelFont, metricFont));
            kpi.addCell(kpiCell("库存入库 / 消耗", invStats.addedLots() + " / " + invStats.consumedLots() + " 批", labelFont, metricFont));
            kpi.addCell(kpiCell("本周过期浪费率", String.format("%.1f%%", wasteRate), labelFont, metricFont));
            doc.add(kpi);

            Paragraph macroLine = new Paragraph(
                    String.format("营养素总计：总热量 %s kcal  |  蛋白质 %sg (%s%%)  |  脂肪 %sg (%s%%)  |  碳水 %sg (%s%%)",
                            weekly.totalCalories(), weekly.totalProtein(), weekly.macroRatio().proteinPct(),
                            weekly.totalFat(), weekly.macroRatio().fatPct(),
                            weekly.totalCarb(), weekly.macroRatio().carbPct()),
                    cellFont);
            macroLine.setSpacingAfter(12);
            doc.add(macroLine);

            Paragraph sec1 = new Paragraph("一、近 7 天热量与三大营养素明细", sectionFont);
            sec1.setSpacingBefore(4);
            sec1.setSpacingAfter(8);
            doc.add(sec1);

            PdfPTable nutTable = new PdfPTable(new float[]{2.2f, 1.2f, 1.6f, 1.5f, 1.5f, 1.5f});
            nutTable.setWidthPercentage(100);
            for (String h : List.of("日期", "完成餐数", "热量 (kcal)", "蛋白质 (g)", "脂肪 (g)", "碳水 (g)")) {
                nutTable.addCell(headerCell(h, headerFont));
            }
            int rowIdx = 0;
            for (var day : weekly.daily()) {
                Color bg = (rowIdx++ % 2 == 0) ? Color.WHITE : CREAM;
                nutTable.addCell(bodyCell(day.date().toString(), cellFont, bg, Element.ALIGN_LEFT));
                nutTable.addCell(bodyCell(String.valueOf(day.mealsCount()), cellFont, bg, Element.ALIGN_CENTER));
                nutTable.addCell(bodyCell(day.calories().toPlainString(), cellFont, bg, Element.ALIGN_RIGHT));
                nutTable.addCell(bodyCell(day.protein().toPlainString(), cellFont, bg, Element.ALIGN_RIGHT));
                nutTable.addCell(bodyCell(day.fat().toPlainString(), cellFont, bg, Element.ALIGN_RIGHT));
                nutTable.addCell(bodyCell(day.carb().toPlainString(), cellFont, bg, Element.ALIGN_RIGHT));
            }
            doc.add(nutTable);

            Paragraph sec2 = new Paragraph("二、本周餐单执行记录", sectionFont);
            sec2.setSpacingBefore(16);
            sec2.setSpacingAfter(8);
            doc.add(sec2);

            if (meals.isEmpty()) {
                Paragraph empty = new Paragraph("本周期暂无备餐记录，可在小程序「今日推荐」或「周计划」中一键生成餐单。", labelFont);
                empty.setSpacingAfter(12);
                doc.add(empty);
            } else {
                PdfPTable mealTable = new PdfPTable(new float[]{2.0f, 1.3f, 3.6f, 1.2f, 1.4f});
                mealTable.setWidthPercentage(100);
                for (String h : List.of("日期", "餐次", "菜谱名称", "份数", "状态")) {
                    mealTable.addCell(headerCell(h, headerFont));
                }
                int mIdx = 0;
                for (var meal : meals) {
                    Color bg = (mIdx++ % 2 == 0) ? Color.WHITE : CREAM;
                    mealTable.addCell(bodyCell(meal.planDate().toString(), cellFont, bg, Element.ALIGN_LEFT));
                    mealTable.addCell(bodyCell(SLOT_CN.getOrDefault(meal.mealSlot(), meal.mealSlot()), cellFont, bg, Element.ALIGN_CENTER));
                    mealTable.addCell(bodyCell(meal.recipeName(), cellFont, bg, Element.ALIGN_LEFT));
                    mealTable.addCell(bodyCell(meal.servings() + " 人份", cellFont, bg, Element.ALIGN_CENTER));
                    mealTable.addCell(bodyCell(STATUS_CN.getOrDefault(meal.status(), meal.status()), cellFont, bg, Element.ALIGN_CENTER));
                }
                doc.add(mealTable);
            }

            Paragraph footer = new Paragraph("由 Mealwise 家庭智能备餐管家自动生成 · 珍惜每一份食材", labelFont);
            footer.setSpacingBefore(18);
            footer.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer);
            doc.close();
            return out.toByteArray();
        } catch (Exception failure) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "周报 PDF 生成失败：" + failure.getMessage());
        }
    }

    private BaseFont loadFont() throws Exception {
        if (StringUtils.hasText(configuredFontPath)) {
            String file = configuredFontPath.contains(",") ? configuredFontPath.substring(0, configuredFontPath.indexOf(',')) : configuredFontPath;
            if (Files.exists(Path.of(file))) {
                return BaseFont.createFont(configuredFontPath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            }
        }
        for (String candidate : FONT_CANDIDATES) {
            String file = candidate.contains(",") ? candidate.substring(0, candidate.indexOf(',')) : candidate;
            if (Files.exists(Path.of(file))) {
                return BaseFont.createFont(candidate, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            }
        }
        return BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
    }

    private static PdfPCell kpiCell(String label, String value, Font labelFont, Font valueFont) {
        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(SOFT_GREEN);
        cell.setBorderColor(Color.WHITE);
        cell.setBorderWidth(3f);
        cell.setPadding(10);
        cell.addElement(new Paragraph(label, labelFont));
        Paragraph val = new Paragraph(new Chunk(value, valueFont));
        val.setSpacingBefore(4);
        cell.addElement(val);
        return cell;
    }

    private static PdfPCell headerCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(FOREST);
        cell.setBorderColor(FOREST);
        cell.setPadding(7);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        return cell;
    }

    private static PdfPCell bodyCell(String text, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER);
        cell.setPadding(6);
        cell.setHorizontalAlignment(align);
        return cell;
    }
}
