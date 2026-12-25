package com.mealwise.module.ai;

import com.mealwise.ai.RecognitionService;
import com.mealwise.common.result.R;
import com.mealwise.module.inventory.InventoryAddDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Validated
@RestController
@RequestMapping("/api/v1/ai/recognize")
public class RecognitionController {
    private final RecognitionService recognition;

    public RecognitionController(RecognitionService recognition) {
        this.recognition = recognition;
    }

    @PostMapping(consumes = "multipart/form-data")
    public R<RecognitionService.Result> recognize(@AuthenticationPrincipal Long userId,
                                                   @RequestPart("file") MultipartFile file) {
        return R.ok(recognition.recognize(userId, file));
    }

    @PostMapping(value = "/{logId}/confirm", consumes = "application/json")
    public R<RecognitionService.Confirmation> confirm(@AuthenticationPrincipal Long userId,
                                                       @PathVariable @Positive Long logId,
                                                       @Valid @RequestBody ConfirmationDTO request) {
        return R.ok(recognition.confirm(userId, logId, request.confirmed()));
    }

    public record ConfirmationDTO(@NotEmpty @Size(max = 100) List<@NotNull @Valid InventoryAddDTO> confirmed) {}
}
