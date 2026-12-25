package com.mealwise.ai;

import com.mealwise.entity.Inventory;
import com.mealwise.module.inventory.InventoryAddDTO;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface RecognitionService {
    Result recognize(Long userId, MultipartFile upload);

    Confirmation confirm(Long userId, Long logId, List<InventoryAddDTO> confirmed);

    record Result(Long logId, List<RecognitionCandidate> candidates) {}

    record Confirmation(List<Inventory> added) {}
}
