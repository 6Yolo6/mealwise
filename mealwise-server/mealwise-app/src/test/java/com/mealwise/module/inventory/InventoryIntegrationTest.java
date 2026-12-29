package com.mealwise.module.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "MEALWISE_INTEGRATION", matches = "true")
@SpringBootTest
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class InventoryIntegrationTest {
    private static final String INVENTORY = "/api/v1/inventory";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Clock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired InventoryService service;

    private String authorization;
    private LocalDate today;

    @BeforeEach
    void login() throws Exception {
        var result = mvc.perform(post("/api/v1/auth/dev-login"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(1)).andReturn();
        authorization = "Bearer " + json.readTree(result.getResponse().getContentAsByteArray()).at("/data/token").asText();
        today = LocalDate.now(clock);
    }

    @Test
    void requiresAuthenticationAndIsolatesUsers() throws Exception {
        mvc.perform(get(INVENTORY)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(10002));
        var item = new InventoryAddDTO(42L, BigDecimal.ONE, "个", "fridge", today, today, null, null);
        long foreignId = service.addBatch(2L, List.of(item)).getFirst().getId();
        assertThat(data(get(INVENTORY)).path("records").findValuesAsText("id")).doesNotContain(String.valueOf(foreignId));
        assertThat(data(get(INVENTORY + "/expiring")).findValuesAsText("id")).doesNotContain(String.valueOf(foreignId));
        assertThat(logs(foreignId).path("total").asLong()).isZero();
        mvc.perform(put(INVENTORY + "/{id}", foreignId).header(AUTHORIZATION, authorization)
                        .contentType(APPLICATION_JSON).content("{\"quantity\":0}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(10004));
        mvc.perform(delete(INVENTORY + "/{id}", foreignId).header(AUTHORIZATION, authorization))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(10004));
        assertThat(jdbc.queryForObject("SELECT quantity FROM inventory WHERE id = ? AND deleted = 0", BigDecimal.class, foreignId))
                .isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void addsSearchesAdjustsAndSoftDeletesWithAuditTrail() throws Exception {
        var foods = data(get("/api/v1/food-items").param("keyword", "番茄"));
        assertThat(foods.path("records").findValuesAsText("id")).contains("42");
        var food = data(get("/api/v1/food-items/42"));
        assertThat(food.path("name").asText()).isEqualTo("西红柿");
        var added = data(post(INVENTORY).contentType(APPLICATION_JSON).content("""
                {"foodId":42,"quantity":3,"unit":"个","purchasePrice":5.5,"expireDate":"%s"}
                """.formatted(today.plusDays(2))));
        long id = added.path("id").asLong();
        assertThat(id).isPositive();
        assertThat(added.path("status").asInt()).isEqualTo(2);
        assertThat(added.path("storageType").asText()).isEqualTo("fridge");
        var page = data(get(INVENTORY).param("keyword", "番茄").param("status", "2")
                .param("category", food.path("category").asText()).param("page", "1").param("size", "5"));
        assertThat(page.path("total").asLong()).isPositive();
        assertThat(page.path("current").asInt()).isOne();
        assertThat(page.path("size").asInt()).isEqualTo(5);
        assertThat(page.at("/records/0/id").asLong()).isEqualTo(id);
        assertThat(page.at("/records/0/foodName").asText()).isEqualTo("西红柿");
        var edited = data(put(INVENTORY + "/{id}", id).contentType(APPLICATION_JSON).content("""
                {"quantity":1.5,"note":"已使用一半","purchasePrice":null}
                """));
        assertThat(edited.path("quantity").decimalValue()).isEqualByComparingTo("1.5");
        assertThat(edited.path("purchasePrice").isNull()).isTrue();
        assertThat(edited.path("expireDate").asText()).isEqualTo(today.plusDays(2).toString());
        data(delete(INVENTORY + "/{id}", id));
        assertThat(jdbc.queryForObject("SELECT deleted FROM inventory WHERE id = ?", Integer.class, id)).isOne();
        assertThat(data(get(INVENTORY)).path("records").findValuesAsText("id")).doesNotContain(String.valueOf(id));
        var logPage = logs(id);
        assertThat(logPage.path("total").asLong()).isEqualTo(3);
        assertThat(logPage.path("records").findValuesAsText("changeType")).containsExactly("ADJUST", "ADJUST", "ADD");
        assertThat(logPage.at("/records/1/delta").decimalValue()).isEqualByComparingTo("-1.5");
        assertThat(logPage.at("/records/0/quantityAfter").decimalValue()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void batchRecordsEachLotAndRespectsExpiryBoundaries() throws Exception {
        var before = data(get(INVENTORY + "/overview"));
        var added = data(post(INVENTORY + "/batch").contentType(APPLICATION_JSON).content("""
                [{"foodId":42,"quantity":1,"unit":"个","expireDate":"%s"},
                 {"foodId":1,"quantity":2,"unit":"个","expireDate":"%s"},
                 {"foodId":1,"quantity":3,"unit":"个","expireDate":"%s"},
                 {"foodId":42,"quantity":4,"unit":"个","expireDate":"%s"}]
                """.formatted(today.minusDays(1), today, today.plusDays(2), today.plusDays(3))));
        assertThat(added.findValuesAsText("status")).containsExactly("3", "2", "2", "1");
        for (JsonNode lot : added) {
            var logPage = logs(lot.path("id").asLong());
            assertThat(logPage.path("total").asLong()).isOne();
            assertThat(logPage.at("/records/0/changeType").asText()).isEqualTo("ADD");
            assertThat(logPage.at("/records/0/delta").decimalValue()).isEqualByComparingTo(lot.path("quantity").decimalValue());
        }
        List<String> ids = added.findValuesAsText("id");
        var overview = data(get(INVENTORY + "/overview"));
        assertThat(overview.path("available").asLong()).isEqualTo(before.path("available").asLong() + 3);
        assertThat(overview.path("expiring").asLong()).isEqualTo(before.path("expiring").asLong() + 2);
        assertThat(overview.path("expired").asLong()).isEqualTo(before.path("expired").asLong() + 1);
        var usable = data(get(INVENTORY).param("status", "5").param("size", "3"));
        assertThat(overview.path("items")).isEqualTo(usable.path("records"));
        assertThat(overview.path("available")).isEqualTo(usable.path("total"));
        String thirdStatus = before.path("expiring").asLong() > 0 ? "2" : "1";
        assertThat(usable.path("records").findValuesAsText("status")).containsExactly("2", "2", thirdStatus);
        assertThat(data(get(INVENTORY + "/expiring")).findValuesAsText("id"))
                .containsSubsequence(ids.get(1), ids.get(2)).doesNotContain(ids.get(0), ids.get(3));
        assertThat(data(get(INVENTORY + "/expiring").param("days", "0")).findValuesAsText("id"))
                .contains(ids.get(1)).doesNotContain(ids.get(0), ids.get(2), ids.get(3));
    }

    @Test
    void invalidBatchLeavesNoInventoryOrLogs() throws Exception {
        String rows = "SELECT COUNT(*) FROM inventory WHERE user_id = 1";
        String changes = "SELECT COUNT(*) FROM inventory_log WHERE user_id = 1";
        Long beforeRows = jdbc.queryForObject(rows, Long.class);
        Long beforeChanges = jdbc.queryForObject(changes, Long.class);
        mvc.perform(post(INVENTORY + "/batch").header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON)
                        .content("""
                                [{"foodId":42,"quantity":1,"unit":"个"},{"foodId":1,"quantity":0,"unit":"个"}]
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(10001));
        mvc.perform(post(INVENTORY + "/batch").header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON)
                        .content("""
                                [{"foodId":42,"quantity":1,"unit":"个"},{"foodId":9223372036854775807,"quantity":2,"unit":"个"}]
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(20002));
        assertThat(jdbc.queryForObject(rows, Long.class)).isEqualTo(beforeRows);
        assertThat(jdbc.queryForObject(changes, Long.class)).isEqualTo(beforeChanges);
    }

    @Test
    void storesCustomFoodWithOptionalPhotoAndSupportsEditingAndDictionaryLinking() throws Exception {
        var image = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "jpeg", bytes);
        String photo = "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        var added = data(post(INVENTORY).contentType(APPLICATION_JSON).content(json.writeValueAsString(
                java.util.Map.of("customName", "自制酸奶酪", "quantity", 2, "unit", "盒", "photo", photo))));
        long id = added.required("id").asLong();
        assertThat(added.required("foodId").isNull()).isTrue();
        var listed = data(get(INVENTORY).param("keyword", "自制酸奶酪")).at("/records/0");
        assertThat(listed.required("foodName").asText()).isEqualTo("自制酸奶酪");
        assertThat(listed.required("photo").asText()).isEqualTo(photo);
        assertThat(listed.required("expireDate").isNull()).isTrue();
        data(put(INVENTORY + "/" + id).contentType(APPLICATION_JSON)
                .content("{\"quantity\":1,\"photo\":\"\"}"));
        listed = data(get(INVENTORY).param("keyword", "自制酸奶酪")).at("/records/0");
        assertThat(listed.required("photo").isNull()).isTrue();
        assertThat(listed.required("foodName").asText()).isEqualTo("自制酸奶酪");
        data(put(INVENTORY + "/" + id).contentType(APPLICATION_JSON)
                .content("{\"foodId\":1,\"unit\":\"个\",\"expireDate\":null}"));
        assertThat(jdbc.queryForObject("SELECT custom_name FROM inventory WHERE id=?", String.class, id)).isNull();
        assertThat(data(get(INVENTORY).param("keyword", "鸡蛋")).path("records").findValuesAsText("id"))
                .contains(Long.toString(id));
    }

    @Test
    void rejectsMissingNamesAndInvalidPhotosAndRollsBackTheWholeBatch() throws Exception {
        Long before = jdbc.queryForObject("SELECT COUNT(*) FROM inventory", Long.class);
        for (String payload : List.of(
                "{\"quantity\":1,\"unit\":\"盒\"}",
                "{\"customName\":\"  \",\"quantity\":1,\"unit\":\"盒\"}",
                "{\"foodId\":1,\"customName\":\"重复身份\",\"quantity\":1,\"unit\":\"个\"}",
                "{\"customName\":\"自制食物\",\"quantity\":1,\"unit\":\"盒\",\"photo\":\"data:image/jpeg;base64,bm90YW5pbWFnZQ==\"}")) {
            mvc.perform(post(INVENTORY).header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON)
                    .content(payload)).andExpect(status().isBadRequest());
        }
        mvc.perform(post(INVENTORY + "/batch").header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON)
                .content("[{\"customName\":\"自制食物\",\"quantity\":1,\"unit\":\"盒\"},{\"quantity\":1,\"unit\":\"盒\"}]"))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM inventory", Long.class)).isEqualTo(before);
    }

    private JsonNode logs(long id) throws Exception {
        return data(get(INVENTORY + "/logs").param("inventoryId", Long.toString(id)));
    }

    private JsonNode data(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request.header(AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("data");
    }
}
