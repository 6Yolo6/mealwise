package com.mealwise.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.AiRecognitionLog;
import com.mealwise.mapper.AiRecognitionLogMapper;
import com.mealwise.module.inventory.InventoryAddDTO;
import com.mealwise.module.inventory.InventoryService;
import com.networknt.schema.JsonSchema;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecognitionServiceImpl implements RecognitionService {
    private static final String SYSTEM_PROMPT = """
            你是食材识别助手。请识别照片中的所有食材，仅输出 JSON 数组，不要解释。
            只列出可确认且置信度不低于 0.5 的食材，名称使用中文。没有可确认的食材时返回 []。
            无法确定数量时 quantity 填 null，不要猜测。示例：
            [{"name":"西红柿","quantity":3,"unit":"个","confidence":0.95}]
            """;

    private final RecognitionImages images;
    private final AiGatewayService gateway;
    private final JsonSchema recognitionSchema;
    private final FoodNormalizer normalizer;
    private final AiRecognitionLogMapper logs;
    private final InventoryService inventory;
    private final ObjectMapper json;

    @Override
    public Result recognize(Long userId, MultipartFile upload) {
        long start = System.nanoTime();
        var image = images.upload(userId, upload);
        try {
            var reply = gateway.vision(new AiGatewayService.VisionRequest(
                    image.dataUrl(), SYSTEM_PROMPT, "识别图中的食材、数量、单位与置信度。", recognitionSchema));
            if (reply.error() != null) {
                throw new BizException(reply.error());
            }
            var candidates = normalize(reply.data());
            var entry = new AiRecognitionLog();
            entry.setUserId(userId);
            entry.setImgUrl(image.uri());
            entry.setModelUsed(reply.model());
            entry.setRawResponse(reply.rawResponse());
            entry.setCandidates(json.valueToTree(candidates));
            entry.setLatencyMs((int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            if (logs.insert(entry) != 1) {
                throw new BizException(ErrorCode.INTERNAL_ERROR);
            }
            log.info("recognition userId={} logId={} model={} candidates={} latencyMs={}",
                    userId, entry.getId(), entry.getModelUsed(), candidates.size(), entry.getLatencyMs());
            return new Result(entry.getId(), candidates);
        } catch (RuntimeException failure) {
            images.discard(image);
            throw failure;
        }
    }

    private List<RecognitionCandidate> normalize(JsonNode items) {
        List<JsonNode> accepted = new ArrayList<>();
        for (var item : items) {
            if (item.get("confidence").doubleValue() >= 0.5) {
                accepted.add(item);
            }
        }
        var names = accepted.stream().map(item -> item.get("name").asText().strip()).toList();
        var matches = normalizer.normalizeAll(names);
        List<RecognitionCandidate> candidates = new ArrayList<>(accepted.size());
        for (int index = 0; index < accepted.size(); index++) {
            var item = accepted.get(index);
            var match = matches.get(index);
            var quantity = item.get("quantity");
            candidates.add(new RecognitionCandidate(match.foodId(),
                    match.foodId() == null ? names.get(index) : match.matchedName(),
                    quantity.isNull() ? null : quantity.decimalValue(), item.get("unit").asText(),
                    item.get("confidence").doubleValue(), match.type()));
        }
        return candidates;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Confirmation confirm(Long userId, Long logId, List<InventoryAddDTO> confirmed) {
        var change = new AiRecognitionLog();
        change.setConfirmed(json.valueToTree(confirmed));
        var owned = Wrappers.<AiRecognitionLog>lambdaQuery()
                .eq(AiRecognitionLog::getId, logId).eq(AiRecognitionLog::getUserId, userId);
        if (logs.update(change, owned.isNull(AiRecognitionLog::getConfirmed)) != 1) {
            if (!logs.exists(Wrappers.<AiRecognitionLog>lambdaQuery()
                    .eq(AiRecognitionLog::getId, logId).eq(AiRecognitionLog::getUserId, userId))) {
                throw new BizException(ErrorCode.NOT_FOUND, "识别记录不存在");
            }
            throw new BizException(ErrorCode.CONFLICT, "该照片已确认入库，请刷新库存");
        }
        return new Confirmation(inventory.addFromRecognition(userId, logId, confirmed));
    }
}
