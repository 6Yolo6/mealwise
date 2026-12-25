package com.mealwise.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class VoiceParseServiceTest {
    @Test
    void parsesChineseNumeralsAndCommonSpokenPhrases() {
        assertThat(VoiceParseServiceImpl.parseNumber("两")).isEqualByComparingTo("2");
        assertThat(VoiceParseServiceImpl.parseNumber("半")).isEqualByComparingTo("0.5");
        assertThat(VoiceParseServiceImpl.parseNumber("十二")).isEqualByComparingTo("12");
        assertThat(VoiceParseServiceImpl.parseNumber("3.5")).isEqualByComparingTo("3.5");

        var segments = VoiceParseServiceImpl.extractSegments("刚买了两个鸡蛋、半斤猪肉和3根黄瓜");
        assertThat(segments).hasSize(3);
        assertThat(segments.get(0).rawName()).isEqualTo("鸡蛋");
        assertThat(segments.get(0).quantity()).isEqualByComparingTo("2");
        assertThat(segments.get(0).unit()).isEqualTo("个");
        assertThat(segments.get(1).rawName()).isEqualTo("猪肉");
        assertThat(segments.get(1).quantity()).isEqualByComparingTo("0.5");
        assertThat(segments.get(1).unit()).isEqualTo("斤");
        assertThat(segments.get(2).rawName()).isEqualTo("黄瓜");
        assertThat(segments.get(2).quantity()).isEqualByComparingTo("3");
        assertThat(segments.get(2).unit()).isEqualTo("根");
    }

    @Test
    void parsesNameFirstPhrases() {
        var segments = VoiceParseServiceImpl.extractSegments("西红柿3个，鸡蛋一打，大蒜");
        assertThat(segments).hasSize(3);
        assertThat(segments.get(0).rawName()).isEqualTo("西红柿");
        assertThat(segments.get(0).quantity()).isEqualByComparingTo("3");
        assertThat(segments.get(0).unit()).isEqualTo("个");
        assertThat(segments.get(1).rawName()).isEqualTo("鸡蛋");
        assertThat(segments.get(1).quantity()).isEqualByComparingTo("1");
        assertThat(segments.get(1).unit()).isEqualTo("打");
        assertThat(segments.get(2).rawName()).isEqualTo("大蒜");
        assertThat(segments.get(2).quantity()).isEqualByComparingTo(BigDecimal.ONE);
    }
}
