package com.mealwise.module.ai;

import com.mealwise.ai.RecognitionService;
import com.mealwise.ai.VoiceParseService;
import com.mealwise.common.result.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/ai/voice-parse")
@RequiredArgsConstructor
public class VoiceController {
    private final VoiceParseService voiceParseService;

    public record VoiceTextDTO(@NotBlank @Size(max = 500) String text) {}

    @PostMapping(consumes = "application/json")
    public R<RecognitionService.Result> parseText(@AuthenticationPrincipal Long userId,
                                                  @Valid @RequestBody VoiceTextDTO input) {
        return R.ok(voiceParseService.parse(userId, input.text()));
    }

    @PostMapping(consumes = "multipart/form-data")
    public R<RecognitionService.Result> parseMultipart(@AuthenticationPrincipal Long userId,
                                                       @RequestParam(value = "text", required = false) @Size(max = 500) String text,
                                                       @RequestPart(value = "file", required = false) MultipartFile ignoredAudio) {
        return R.ok(voiceParseService.parse(userId, text));
    }
}
