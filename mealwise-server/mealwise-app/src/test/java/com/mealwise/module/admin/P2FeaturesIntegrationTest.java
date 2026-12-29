package com.mealwise.module.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.module.auth.WechatClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "MEALWISE_INTEGRATION", matches = "true")
@SpringBootTest(properties = {"WX_APP_ID=mock", "WX_APP_SECRET=mock", "MEALWISE_ADMIN_IDS=1"})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class P2FeaturesIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Clock clock;
    @MockitoBean WechatClient wechat;

    private String adminAuth;
    private String memberAuth;
    private Long memberId;

    @BeforeEach
    void setup() throws Exception {
        var devResp = mvc.perform(post("/api/v1/auth/dev-login"))
                .andExpect(status().isOk()).andReturn().getResponse();
        adminAuth = "Bearer " + json.readTree(devResp.getContentAsByteArray()).at("/data/token").asText();

        String openid = "wx_p2_" + UUID.randomUUID();
        when(wechat.exchange("member-code")).thenReturn(openid);
        var wxResp = mvc.perform(post("/api/v1/auth/wx-login").contentType(APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", "member-code"))))
                .andExpect(status().isOk()).andReturn().getResponse();
        var wxData = json.readTree(wxResp.getContentAsByteArray()).required("data");
        memberAuth = "Bearer " + wxData.required("token").asText();
        memberId = wxData.required("userId").asLong();
    }

    @Test
    void voiceParseAndConfirmAddsInventoryIdempotently() throws Exception {
        var parsed = ok(mvc.perform(post("/api/v1/ai/voice-parse")
                .header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content("{\"text\":\"加了两个鸡蛋和3个番茄\"}")));
        long logId = parsed.required("logId").asLong();
        assertThat(parsed.required("candidates")).hasSize(2);
        assertThat(parsed.at("/candidates/0/foodId").asLong()).isEqualTo(1L);
        assertThat(parsed.at("/candidates/1/foodId").asLong()).isEqualTo(42L);

        String confirmBody = """
                {"confirmed":[
                  {"foodId":1,"quantity":2,"unit":"个","storageType":"fridge"},
                  {"foodId":42,"quantity":3,"unit":"个","storageType":"fridge"}
                ]}
                """;
        var confirmed = ok(mvc.perform(post("/api/v1/ai/recognize/{id}/confirm", logId)
                .header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content(confirmBody)));
        assertThat(confirmed.required("added")).hasSize(2);

        mvc.perform(post("/api/v1/ai/recognize/{id}/confirm", logId)
                        .header(AUTHORIZATION, memberAuth)
                        .contentType(APPLICATION_JSON)
                        .content(confirmBody))
                .andExpect(status().isConflict());
    }

    @Test
    void keepsNumeralsInsideFoodNamesAndAllowsUnknownIngredientsWithoutDictionaryEntries() throws Exception {
        var parsed = ok(mvc.perform(post("/api/v1/ai/voice-parse").header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content("{\"text\":\"三文鱼、五花肉、四季豆、八角、十三香、两盒自制豆乳布丁和三文鱼2斤\"}")));
        assertThat(parsed.required("candidates").findValuesAsText("name"))
                .containsExactly("三文鱼", "五花肉", "四季豆", "八角", "十三香", "自制豆乳布丁", "三文鱼");
        assertThat(parsed.at("/candidates/0/quantity").decimalValue()).isEqualByComparingTo("1");
        assertThat(parsed.at("/candidates/5/foodId").isNull()).isTrue();
        assertThat(parsed.at("/candidates/5/quantity").decimalValue()).isEqualByComparingTo("2");
        assertThat(parsed.at("/candidates/6/quantity").decimalValue()).isEqualByComparingTo("1000");
        assertThat(parsed.at("/candidates/6/unit").asText()).isEqualTo("克");
        var confirmation = ok(mvc.perform(post("/api/v1/ai/recognize/{id}/confirm", parsed.required("logId").asLong())
                .header(AUTHORIZATION, memberAuth).contentType(APPLICATION_JSON)
                .content("{\"confirmed\":[{\"customName\":\"自制豆乳布丁\",\"quantity\":2,\"unit\":\"盒\"}]}")));
        assertThat(confirmation.at("/added/0/customName").asText()).isEqualTo("自制豆乳布丁");
        var device = ok(mvc.perform(post("/api/v1/ai/device-recognition").header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content("{\"name\":\"自制豆乳布丁\",\"unit\":\"盒\",\"confidence\":0.8}")));
        assertThat(device.at("/candidates/0/name").asText()).isEqualTo("自制豆乳布丁");
        assertThat(device.at("/candidates/0/foodId").isNull()).isTrue();
        assertThat(device.at("/candidates/0/quantity").isNull()).isTrue();
    }

    @Test
    void computesWeeklyNutritionAndExportsValidChinesePdf() throws Exception {
        LocalDate today = LocalDate.now(clock);
        mvc.perform(post("/api/v1/inventory")
                        .header(AUTHORIZATION, memberAuth)
                        .contentType(APPLICATION_JSON)
                        .content("{\"foodId\":1,\"quantity\":6,\"unit\":\"个\",\"storageType\":\"fridge\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/inventory")
                        .header(AUTHORIZATION, memberAuth)
                        .contentType(APPLICATION_JSON)
                        .content("{\"foodId\":42,\"quantity\":4,\"unit\":\"个\",\"storageType\":\"fridge\"}"))
                .andExpect(status().isOk());

        var plan = ok(mvc.perform(post("/api/v1/meal-plans")
                .header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of(
                        "recipeId", 1, "planDate", today.toString(), "mealSlot", "dinner", "servings", 2)))));
        long planId = plan.required("id").asLong();
        ok(mvc.perform(put("/api/v1/meal-plans/{id}/status", planId)
                .header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content("{\"status\":\"cooking\"}")));
        ok(mvc.perform(put("/api/v1/meal-plans/{id}/status", planId)
                .header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content("{\"status\":\"done\"}")));

        var nutrition = ok(mvc.perform(get("/api/v1/nutrition/weekly")
                .header(AUTHORIZATION, memberAuth)
                .param("endDate", today.toString())));
        assertThat(nutrition.required("daily")).hasSize(7);
        assertThat(nutrition.required("totalMeals").asInt()).isEqualTo(1);
        assertThat(nutrition.required("totalCalories").asDouble()).isGreaterThan(150.0);
        assertThat(nutrition.required("totalProtein").asDouble()).isGreaterThan(10.0);

        byte[] pdf = mvc.perform(get("/api/v1/reports/weekly-pdf")
                        .header(AUTHORIZATION, memberAuth)
                        .param("startDate", today.minusDays(6).toString()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(pdf.length).isGreaterThan(1500);
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void enforcesAdminCrudAndTracksDashboardCtrAndUsers() throws Exception {
        String newFood = """
                {"name":"测试秋葵","aliases":["羊角豆"],"category":"蔬菜","unitDefault":"克","unitOptions":["克","斤"],
                 "fridgeDays":4,"caloriesPer100g":33,"proteinPer100g":2,"fatPer100g":0.2,"carbPer100g":7}
                """;
        mvc.perform(post("/api/v1/food-items").header(AUTHORIZATION, memberAuth)
                        .contentType(APPLICATION_JSON).content(newFood))
                .andExpect(status().isForbidden());

        var createdFood = ok(mvc.perform(post("/api/v1/food-items").header(AUTHORIZATION, adminAuth)
                .contentType(APPLICATION_JSON).content(newFood)));
        long foodId = createdFood.required("id").asLong();
        assertThat(createdFood.required("name").asText()).isEqualTo("测试秋葵");
        var cleared = ok(mvc.perform(put("/api/v1/food-items/{id}", foodId).header(AUTHORIZATION, adminAuth)
                .contentType(APPLICATION_JSON).content("""
                        {"name":"测试秋葵","category":"蔬菜","unitDefault":"克","fridgeDays":null}
                        """)));
        assertThat(cleared.required("fridgeDays").isNull()).isTrue();
        assertThat(cleared.required("caloriesPer100g").isNull()).isTrue();

        var createdRecipe = ok(mvc.perform(post("/api/v1/recipes").header(AUTHORIZATION, adminAuth)
                .contentType(APPLICATION_JSON)
                .content("""
                        {"name":"白灼测试秋葵","cuisineType":"中餐","mealType":"晚餐","cookingTime":10,"difficulty":1,"servings":2,
                         "tags":["清淡"],"applianceRequired":[],"calorieTotal":120,
                         "ingredients":[{"foodId":%d,"quantity":200,"unit":"克","isOptional":false}],
                         "steps":[{"stepNo":1,"description":"焯水两分钟","durationSec":120},{"stepNo":2,"description":"淋酱油装盘","durationSec":60}]}
                        """.formatted(foodId))));
        long recipeId = createdRecipe.required("id").asLong();
        assertThat(createdRecipe.required("steps")).hasSize(2);
        var revised = ok(mvc.perform(put("/api/v1/recipes/{id}", recipeId).header(AUTHORIZATION, adminAuth)
                .contentType(APPLICATION_JSON).content("""
                        {"name":"白灼测试秋葵","mealType":null,"calorieTotal":null,
                         "ingredients":[{"foodId":%d,"quantity":200,"unit":"克"}],
                         "steps":[{"description":"煮熟后装盘"}]}
                        """.formatted(foodId))));
        assertThat(revised.required("mealType").isNull()).isTrue();
        assertThat(revised.required("calorieTotal").isNull()).isTrue();

        ok(mvc.perform(post("/api/v1/events").header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON).content("{\"type\":\"recommend_view\",\"recipeId\":" + recipeId + "}")));
        ok(mvc.perform(post("/api/v1/events").header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON).content("{\"type\":\"recommend_click\",\"recipeId\":" + recipeId + "}")));

        var users = ok(mvc.perform(get("/api/v1/admin/users").header(AUTHORIZATION, adminAuth)));
        assertThat(users.required("total").asLong()).isGreaterThanOrEqualTo(2L);
        assertThat(users.toString()).doesNotContain("wx_p2_");

        var dashboard = ok(mvc.perform(get("/api/v1/admin/dashboard").header(AUTHORIZATION, adminAuth)));
        assertThat(dashboard.required("recommendViews").asLong()).isGreaterThanOrEqualTo(1L);
        assertThat(dashboard.required("recommendClicks").asLong()).isGreaterThanOrEqualTo(1L);
        assertThat(dashboard.required("wasteTrend")).hasSize(6);
        assertThat(dashboard.required("recognitionTrend")).hasSize(7);

        ok(mvc.perform(delete("/api/v1/recipes/{id}", recipeId).header(AUTHORIZATION, adminAuth)));
        ok(mvc.perform(delete("/api/v1/food-items/{id}", foodId).header(AUTHORIZATION, adminAuth)));
    }

    @Test
    void sharesHouseholdInventoryAcrossMembers() throws Exception {
        when(wechat.exchange("owner-code")).thenReturn("wx_p2_owner_" + UUID.randomUUID());
        var owner = ok(mvc.perform(post("/api/v1/auth/wx-login").contentType(APPLICATION_JSON)
                .content("{\"code\":\"owner-code\"}")));
        String adminAuth = "Bearer " + owner.required("token").asText();
        var created = ok(mvc.perform(post("/api/v1/household").header(AUTHORIZATION, adminAuth)
                .contentType(APPLICATION_JSON).content("{\"name\":\"阳光小厨\"}")));
        assertThat(created.required("name").asText()).isEqualTo("阳光小厨");
        var invite = ok(mvc.perform(post("/api/v1/household/invite").header(AUTHORIZATION, adminAuth)));
        String code = invite.required("code").asText();

        var joined = ok(mvc.perform(post("/api/v1/household/join").header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON).content(json.writeValueAsString(Map.of("code", code)))));
        assertThat(joined.required("members")).hasSize(2);

        ok(mvc.perform(post("/api/v1/inventory").header(AUTHORIZATION, memberAuth)
                .contentType(APPLICATION_JSON)
                .content("{\"foodId\":32,\"quantity\":5,\"unit\":\"个\",\"storageType\":\"fridge\",\"note\":\"共享苹果\"}")));

        var ownerList = ok(mvc.perform(get("/api/v1/inventory").header(AUTHORIZATION, adminAuth).param("keyword", "苹果")));
        assertThat(ownerList.required("total").asLong()).isGreaterThanOrEqualTo(1L);

        ok(mvc.perform(delete("/api/v1/household/members/{id}", memberId).header(AUTHORIZATION, adminAuth)));
        ok(mvc.perform(delete("/api/v1/household").header(AUTHORIZATION, adminAuth)));
    }

    private JsonNode ok(org.springframework.test.web.servlet.ResultActions actions) throws Exception {
        var bytes = actions.andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(bytes).required("data");
    }
}
