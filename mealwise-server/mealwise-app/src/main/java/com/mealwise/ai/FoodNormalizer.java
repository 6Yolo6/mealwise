package com.mealwise.ai;

import com.mealwise.entity.FoodItem;
import com.mealwise.mapper.FoodItemMapper;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FoodNormalizer {
    private final FoodItemMapper mapper;

    public enum MatchType { EXACT, ALIAS, FUZZY, CONTAIN, NONE }

    public record FoodMatchResult(Long foodId, String matchedName, MatchType type, double score) {}

    public FoodMatchResult normalize(String rawName) {
        return normalizeAll(List.of(rawName == null ? "" : rawName)).getFirst();
    }

    public List<FoodMatchResult> normalizeAll(List<String> rawNames) {
        if (rawNames.isEmpty()) {
            return List.of();
        }
        var dictionary = dictionary();
        return rawNames.stream().map(dictionary::match).toList();
    }

    Dictionary dictionary() {
        var foods = mapper.selectList(null).stream().sorted(Comparator.comparing(FoodItem::getId)).toList();
        var names = new HashMap<String, FoodMatchResult>();
        for (FoodItem food : foods) {
            names.putIfAbsent(key(food.getName()), new FoodMatchResult(food.getId(), food.getName(), MatchType.EXACT, 1));
        }
        for (FoodItem food : foods) {
            if (food.getAliases() == null) continue;
            for (String alias : food.getAliases()) {
                names.putIfAbsent(key(alias), new FoodMatchResult(food.getId(), food.getName(), MatchType.ALIAS, 0.95));
            }
        }
        return new Dictionary(foods, names);
    }

    record Dictionary(List<FoodItem> foods, Map<String, FoodMatchResult> names) {
        boolean known(String raw) {
            return names.containsKey(key(raw));
        }

        FoodMatchResult match(String raw) {
            String name = key(raw);
            var known = names.get(name);
            return known != null ? known : approximate(name, foods);
        }
    }

    private static FoodMatchResult approximate(String name, List<FoodItem> foods) {
        var best = new FoodMatchResult(null, null, MatchType.NONE, 0);
        if (name.length() < 2) {
            return best;
        }
        boolean ambiguous = false;
        for (FoodItem food : foods) {
            String standard = key(food.getName());
            if (standard.length() < 2) continue;
            if (Math.max(name.length(), standard.length()) >= 3
                    && (name.contains(standard) || standard.contains(name) || name.charAt(0) == standard.charAt(0))
                    && oneEditApart(name, standard)) {
                ambiguous = best.type() == MatchType.FUZZY;
                best = new FoodMatchResult(food.getId(), food.getName(), MatchType.FUZZY, 0.8);
            } else if (best.score() < 0.8 && name.contains(standard)) {
                double similarity = (double) Math.min(name.length(), standard.length()) / Math.max(name.length(), standard.length());
                double score = 0.5 + similarity * 0.25;
                if (score > best.score()) {
                    best = new FoodMatchResult(food.getId(), food.getName(), MatchType.CONTAIN, score);
                    ambiguous = false;
                } else if (score == best.score()) {
                    ambiguous = true;
                }
            }
        }
        return ambiguous ? new FoodMatchResult(null, null, MatchType.NONE, 0) : best;
    }

    private static String key(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFKC).strip().toLowerCase(Locale.ROOT);
    }

    private static boolean oneEditApart(String left, String right) {
        if (left.length() > right.length()) {
            return oneEditApart(right, left);
        }
        if (right.length() - left.length() > 1) {
            return false;
        }
        int offset = 0;
        while (offset < left.length() && left.charAt(offset) == right.charAt(offset)) {
            offset++;
        }
        if (offset == left.length()) {
            return true;
        }
        int resume = left.length() == right.length() ? offset + 1 : offset;
        return left.regionMatches(resume, right, offset + 1, left.length() - resume);
    }
}
