package com.mealwise.module.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.ai.FoodNormalizer;
import com.mealwise.ai.RecognitionCandidate;
import com.mealwise.ai.RecognitionService;
import com.mealwise.common.result.R;
import com.mealwise.entity.AiRecognitionLog;
import com.mealwise.mapper.AiRecognitionLogMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class DeviceModelController {
    private final ObjectMapper json;
    private final FoodNormalizer normalizer;
    private final AiRecognitionLogMapper logs;
    @Value("${mealwise.device-model-directory:.local/device-model}")
    private String directory;

    @GetMapping("/api/v1/media/device-model/manifest")
    public R<JsonNode> manifest() throws IOException {
        var file = new FileSystemResource(Path.of(directory).resolve("manifest.json"));
        if (!file.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "端侧模型尚未准备");
        try (var stream = file.getInputStream()) {
            return R.ok(json.readTree(stream));
        }
    }

    @GetMapping("/api/v1/media/device-model/food-vision.onnx")
    public ResponseEntity<FileSystemResource> model() throws IOException {
        var file = new FileSystemResource(Path.of(directory).resolve("food-vision.onnx"));
        if (!file.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentLength(file.contentLength())
                .contentType(MediaType.APPLICATION_OCTET_STREAM).body(file);
    }

    @PostMapping("/api/v1/ai/device-recognition")
    public R<RecognitionService.Result> recognize(@AuthenticationPrincipal Long userId,
                                                  @Valid @RequestBody DeviceResult input) {
        var match = normalizer.normalize(input.name());
        var candidate = new RecognitionCandidate(match.foodId(),
                match.foodId() == null ? input.name().strip() : match.matchedName(),
                null, input.unit(), input.confidence(), match.type());
        var candidates = List.of(candidate);
        var entry = new AiRecognitionLog();
        entry.setUserId(userId);
        entry.setImgUrl("device://input");
        entry.setModelUsed("tinyclip-device");
        entry.setRawResponse(json.valueToTree(input).toString());
        entry.setCandidates(json.valueToTree(candidates));
        entry.setLatencyMs(0);
        logs.insert(entry);
        return R.ok(new RecognitionService.Result(entry.getId(), candidates));
    }

    public record DeviceResult(@NotBlank @Size(max = 64) String name,
                               @NotBlank @Size(max = 16) String unit,
                               @DecimalMin("0.5") @DecimalMax("1") double confidence) {}
}
