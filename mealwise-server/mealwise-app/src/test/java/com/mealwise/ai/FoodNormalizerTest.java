package com.mealwise.ai;

import static com.mealwise.ai.FoodNormalizer.MatchType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.mealwise.entity.FoodItem;
import com.mealwise.mapper.FoodItemMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class FoodNormalizerTest {
    private final FoodItemMapper mapper = mock(FoodItemMapper.class);
    private final FoodNormalizer normalizer = new FoodNormalizer(mapper);

    @Test
    void ranksMatchesAcrossTheWholeDictionaryAndLoadsItOncePerBatch() {
        when(mapper.selectList(null)).thenReturn(List.of(food(1, "红柿", "西红柿"), food(2, "西红柿", "番茄", "tomato")));
        var result = normalizer.normalizeAll(List.of("西红柿", "  ＴＯＭＡＴＯ  ", "西红市", "有机西红柿", "黑巧克力", " "));
        assertThat(result).extracting(FoodNormalizer.FoodMatchResult::type)
                .containsExactly(EXACT, ALIAS, FUZZY, CONTAIN, NONE, NONE);
        assertThat(result).extracting(FoodNormalizer.FoodMatchResult::foodId)
                .containsExactly(2L, 2L, 2L, 2L, null, null);
        verify(mapper).selectList(null);
    }

    @Test
    void acceptsOneInsertionOrDeletionButNotTwoSubstitutions() {
        when(mapper.selectList(null)).thenReturn(List.of(food(42, "西红柿", "番茄")));
        assertThat(normalizer.normalizeAll(List.of("红柿", "西红小柿", "西红柿子", "青白柿", "番茄")))
                .extracting(FoodNormalizer.FoodMatchResult::type).containsExactly(FUZZY, FUZZY, FUZZY, NONE, ALIAS);
    }

    private FoodItem food(long id, String name, String... aliases) {
        var food = new FoodItem();
        food.setId(id);
        food.setName(name);
        food.setAliases(List.of(aliases));
        return food;
    }
}
