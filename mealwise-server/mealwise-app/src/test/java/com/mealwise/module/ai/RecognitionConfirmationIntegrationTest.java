package com.mealwise.module.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.entity.AiRecognitionLog;
import com.mealwise.mapper.AiRecognitionLogMapper;
import io.minio.MinioClient;
import java.time.Clock;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "MEALWISE_INTEGRATION", matches = "true")
@SpringBootTest
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class RecognitionConfirmationIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AiRecognitionLogMapper logs;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;
    private String authorization;

    @BeforeEach
    void login() throws Exception {
        var result = mvc.perform(post("/api/v1/auth/dev-login"))
                .andExpect(status().isOk()).andReturn();
        authorization = "Bearer " + json.readTree(result.getResponse().getContentAsByteArray())
                .at("/data/token").asText();
    }

    @Test
    void confirmsOnceAndKeepsRecognitionAndInventoryAuditsAtomic() throws Exception {
        var record = recognitionLog(1L);
        logs.insert(record);
        String payload = """
                {"confirmed":[{"foodId":42,"quantity":2,"unit":"个","storageType":"fridge","purchaseDate":"%s"}]}
                """.formatted(LocalDate.now(clock));

        mvc.perform(post("/api/v1/ai/recognize/{logId}/confirm", record.getId())
                        .header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.added[0].foodId").value(42))
                .andExpect(jsonPath("$.data.added[0].quantity").value(2));
        mvc.perform(post("/api/v1/ai/recognize/{logId}/confirm", record.getId())
                        .header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(10005));

        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_log WHERE ref_type = 'ai_recognition' AND ref_id = ?",
                Long.class, record.getId())).isOne();
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT confirmed IS NOT NULL FROM ai_recognition_log WHERE id = ?",
                Integer.class, record.getId())).isOne();
    }

    @Test
    void cannotConfirmAnotherUsersRecognition() throws Exception {
        var record = recognitionLog(2L);
        logs.insert(record);

        mvc.perform(post("/api/v1/ai/recognize/{logId}/confirm", record.getId())
                        .header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON)
                        .content("{\"confirmed\":[{\"foodId\":42,\"quantity\":2,\"unit\":\"个\"}]}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(10004));

        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT confirmed IS NULL FROM ai_recognition_log WHERE id = ?", Integer.class, record.getId())).isOne();
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_log WHERE ref_type = 'ai_recognition' AND ref_id = ?",
                Long.class, record.getId())).isZero();
    }

    private static AiRecognitionLog recognitionLog(Long userId) {
        var record = new AiRecognitionLog();
        record.setUserId(userId);
        record.setImgUrl("s3://ai-recognition/integration-test.jpg");
        record.setCandidates(com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode());
        return record;
    }
}
