package com.mealwise.ai;

public interface VoiceParseService {
    RecognitionService.Result parse(Long userId, String text);
}
