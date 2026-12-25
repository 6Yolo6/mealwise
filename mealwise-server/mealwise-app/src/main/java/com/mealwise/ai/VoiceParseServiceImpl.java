package com.mealwise.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.AiRecognitionLog;
import com.mealwise.entity.FoodItem;
import com.mealwise.mapper.AiRecognitionLogMapper;
import com.mealwise.mapper.FoodItemMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoiceParseServiceImpl implements VoiceParseService {
    private static final String UNITS = "公斤|千克|毫升|斤|克|两|个|根|盒|瓶|袋|把|颗|棵|块|片|只|头|升|打|份|条|包|罐|枚|串|勺|碗|kg|ml|g";
    private static final String NUM_TOKEN = "(?:\\d+(?:\\.\\d+)?|[零一二两三四五六七八九十百半]+)";
    private static final Pattern SPLIT_PATTERN = Pattern.compile("[，,、。；;\\n]+|\\s*(?:还有|以及|另外|并且|加上|再加|和|跟|与)\\s*|\\s+");
    private static final Pattern LEADING_FILLER = Pattern.compile("^(?:我|刚|刚刚|今天|刚才|帮我|帮忙|请|冰箱里?|厨房里?|往冰箱|放进|放入|放了|加了|加点|买了|买点|买了点|入了|添了|新增|记录|入库|来|有|点)+");
    private static final Pattern TRAILING_FILLER = Pattern.compile("(?:吧|啊|呀|哦|呢|了|的)$");
    private static final Pattern QTY_FIRST = Pattern.compile("^(" + NUM_TOKEN + ")\\s*(" + UNITS + ")?\\s*(?:的)?(.+)$");
    private static final Pattern NAME_FIRST = Pattern.compile("^(.+?)\\s*(" + NUM_TOKEN + ")\\s*(" + UNITS + ")?$");

    private final FoodNormalizer normalizer;
    private final FoodItemMapper foodItems;
    private final AiRecognitionLogMapper logs;
    private final ObjectMapper json;

    record SpokenSegment(String rawName, BigDecimal quantity, String unit) {}

    @Override
    public RecognitionService.Result parse(Long userId, String text) {
        if (!StringUtils.hasText(text)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请说出或输入要入库的食材，例如「加了两个鸡蛋和一斤西红柿」");
        }
        long start = System.nanoTime();
        String cleaned = text.strip();
        var dictionary = normalizer.dictionary();
        List<SpokenSegment> segments = extractSegments(cleaned, dictionary::known);
        if (segments.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "未能从语音内容中提取食材，请换种说法再试");
        }
        var names = segments.stream().map(SpokenSegment::rawName).toList();
        var matches = names.stream().map(dictionary::match).toList();
        var matchedIds = matches.stream().map(FoodNormalizer.FoodMatchResult::foodId)
                .filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, FoodItem> foodById = matchedIds.isEmpty() ? Map.of()
                : foodItems.selectByIds(matchedIds).stream().collect(Collectors.toMap(FoodItem::getId, Function.identity()));

        List<RecognitionCandidate> candidates = new ArrayList<>(segments.size());
        for (int index = 0; index < segments.size(); index++) {
            SpokenSegment seg = segments.get(index);
            var match = matches.get(index);
            FoodItem food = match.foodId() == null ? null : foodById.get(match.foodId());
            BigDecimal qty = seg.quantity();
            String unit = seg.unit();
            if ("g".equals(unit)) unit = "克";
            if ("ml".equals(unit)) unit = "毫升";
            if ("打".equals(unit)) {
                qty = qty.multiply(BigDecimal.valueOf(12));
                unit = "个";
            } else if ("千克".equals(unit) || "公斤".equals(unit) || "kg".equals(unit)) {
                qty = qty.multiply(BigDecimal.valueOf(1000));
                unit = "克";
            } else if ("两".equals(unit)) {
                qty = qty.multiply(BigDecimal.valueOf(50));
                unit = "克";
            }
            if (!StringUtils.hasText(unit)) {
                unit = food == null ? "个" : food.getUnitDefault();
            } else if ("斤".equals(unit) && food != null && food.getUnitOptions() != null
                    && !food.getUnitOptions().contains("斤") && food.getUnitOptions().contains("克")) {
                qty = qty.multiply(BigDecimal.valueOf(500));
                unit = "克";
            }
            double confidence = match.foodId() == null ? 0.65 : Math.max(0.75, match.score());
            candidates.add(new RecognitionCandidate(
                    match.foodId(),
                    match.foodId() == null ? seg.rawName() : match.matchedName(),
                    new BigDecimal(qty.stripTrailingZeros().toPlainString()),
                    unit,
                    confidence,
                    match.type()
            ));
        }

        var entry = new AiRecognitionLog();
        entry.setUserId(userId);
        entry.setImgUrl("voice://input");
        entry.setModelUsed("voice-rule-parser");
        entry.setRawResponse(cleaned);
        entry.setCandidates(json.valueToTree(candidates));
        entry.setLatencyMs((int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        if (logs.insert(entry) != 1) {
            throw new BizException(ErrorCode.INTERNAL_ERROR);
        }
        log.info("voice_parse userId={} logId={} candidates={} latencyMs={}",
                userId, entry.getId(), candidates.size(), entry.getLatencyMs());
        return new RecognitionService.Result(entry.getId(), candidates);
    }

    static List<SpokenSegment> extractSegments(String text) {
        return extractSegments(text, name -> false);
    }

    private static List<SpokenSegment> extractSegments(String text, Predicate<String> known) {
        List<SpokenSegment> result = new ArrayList<>();
        String normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
                .toLowerCase(java.util.Locale.ROOT).replaceAll("(?<=\\d) +(?=" + UNITS + ")", "");
        for (String rawPart : SPLIT_PATTERN.split(normalized)) {
            String part = cleanPhrase(rawPart);
            if (!StringUtils.hasText(part)) {
                continue;
            }
            if (known.test(part)) {
                result.add(new SpokenSegment(part, BigDecimal.ONE, null));
                continue;
            }
            Matcher nameFirst = NAME_FIRST.matcher(part);
            if (nameFirst.matches() && known.test(nameFirst.group(1))) {
                result.add(new SpokenSegment(nameFirst.group(1), parseNumber(nameFirst.group(2)), nameFirst.group(3)));
                continue;
            }
            Matcher qtyFirst = QTY_FIRST.matcher(part);
            if (qtyFirst.matches() && (qtyFirst.group(2) != null || known.test(qtyFirst.group(3)))) {
                BigDecimal qty = parseNumber(qtyFirst.group(1));
                String unit = qtyFirst.group(2);
                String name = cleanPhrase(qtyFirst.group(3));
                if (StringUtils.hasText(name)) {
                    result.add(new SpokenSegment(name, qty, unit));
                    continue;
                }
            }
            if (nameFirst.matches()) {
                String name = cleanPhrase(nameFirst.group(1));
                BigDecimal qty = parseNumber(nameFirst.group(2));
                String unit = nameFirst.group(3);
                if (StringUtils.hasText(name)) {
                    result.add(new SpokenSegment(name, qty, unit));
                    continue;
                }
            }
            result.add(new SpokenSegment(part, BigDecimal.ONE, null));
        }
        return result;
    }

    private static String cleanPhrase(String phrase) {
        if (phrase == null) {
            return "";
        }
        String value = phrase.strip();
        String previous;
        do {
            previous = value;
            value = LEADING_FILLER.matcher(value).replaceFirst("").strip();
            value = TRAILING_FILLER.matcher(value).replaceFirst("").strip();
        } while (!value.equals(previous) && !value.isEmpty());
        return value;
    }

    static BigDecimal parseNumber(String token) {
        if (!StringUtils.hasText(token)) {
            return BigDecimal.ONE;
        }
        String trimmed = token.strip();
        try {
            BigDecimal parsed = new BigDecimal(trimmed);
            return parsed.signum() > 0 ? parsed : BigDecimal.ONE;
        } catch (NumberFormatException ignored) {
            // Parse Chinese numerals below
        }
        if ("半".equals(trimmed)) {
            return new BigDecimal("0.5");
        }
        double total = 0;
        double current = 0;
        boolean hasHalf = false;
        for (int idx = 0; idx < trimmed.length(); idx++) {
            char ch = trimmed.charAt(idx);
            if (ch == '半') {
                hasHalf = true;
                continue;
            }
            int digit = chineseDigit(ch);
            if (digit >= 0) {
                current = digit;
            } else if (ch == '十') {
                total += (current == 0 ? 1 : current) * 10;
                current = 0;
            } else if (ch == '百') {
                total += (current == 0 ? 1 : current) * 100;
                current = 0;
            }
        }
        total += current + (hasHalf ? 0.5 : 0);
        return total > 0 ? BigDecimal.valueOf(total) : BigDecimal.ONE;
    }

    private static int chineseDigit(char ch) {
        return switch (ch) {
            case '零' -> 0;
            case '一' -> 1;
            case '二', '两' -> 2;
            case '三' -> 3;
            case '四' -> 4;
            case '五' -> 5;
            case '六' -> 6;
            case '七' -> 7;
            case '八' -> 8;
            case '九' -> 9;
            default -> -1;
        };
    }
}
