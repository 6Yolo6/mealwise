package com.mealwise.module.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.entity.Leftover;
import com.mealwise.mapper.LeftoverMapper;
import com.mealwise.module.auth.WechatClient;
import com.mealwise.module.notification.ExpireReminderJob;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "MEALWISE_INTEGRATION", matches = "true")
@SpringBootTest(properties = {"WX_APP_ID=mock", "WX_APP_SECRET=mock", "WX_EXPIRE_TEMPLATE_ID=test-template", "MEALWISE_ADMIN_IDS=1"})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class UserIntegrationTest {
    private static final String USER = "/api/v1/user";
    private static final String REMINDER = USER + "/expiry-reminder";
    private static final String APPLIANCES = USER + "/appliances";
    private static final String PREFERENCE = USER + "/preference";
    private static final String SUBSCRIBE = "{\"enabled\":true,\"templateId\":\"test-template\"}";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired LeftoverMapper leftovers;
    @Autowired Clock clock;
    @Autowired ExpireReminderJob job;
    @MockitoBean WechatClient wechat;
    private String openid;
    private String authorization;
    private Long userId;
    private LocalDate today;

    @BeforeEach
    void register() throws Exception {
        openid = "wx_" + UUID.randomUUID();
        when(wechat.exchange("first")).thenReturn(openid);
        var login = login("first");
        assertThat(login.path("isNewUser").asBoolean()).isTrue();
        userId = login.required("userId").asLong();
        authorization = "Bearer " + login.required("token").asText();
        today = LocalDate.now(clock);
    }

    @Test
    void logsIntoSameAccountWithoutReturningOpenidOrAssigningAdmin() throws Exception {
        when(wechat.exchange("second")).thenReturn(openid);
        var repeat = login("second");
        assertThat(repeat.path("isNewUser").asBoolean()).isFalse();
        assertThat(repeat.required("userId").asLong()).isEqualTo(userId);
        var profile = data(get(USER + "/profile"));
        assertThat(profile.required("userId").asLong()).isEqualTo(userId);
        assertThat(profile.required("wechatLinked").asBoolean()).isTrue();
        assertThat(profile.toString()).doesNotContain(openid);
        mvc.perform(get("/api/v1/admin/users").header(AUTHORIZATION, authorization))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(10003));
        mvc.perform(get(USER + "/profile")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/wx-login").contentType(APPLICATION_JSON).content("{\"code\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validatesAndPersistsPreferencesWithFoodNames() throws Exception {
        var defaults = data(get(PREFERENCE));
        assertThat(defaults.required("spicyLevel").asInt()).isEqualTo(2);
        assertThat(defaults.required("timeBudgetWeekend").asInt()).isEqualTo(60);
        data(put(PREFERENCE).contentType(APPLICATION_JSON).content("""
                {"userId":1,"spicyLevel":0,"dietType":"vegetarian","allergyIds":[1,1],"dislikeIds":[42],
                 "flavorTags":["清淡"," 快手菜 "],"timeBudgetMin":20,"timeBudgetWeekend":45}
                """));
        data(put(PREFERENCE).contentType(APPLICATION_JSON).content("{\"spicyLevel\":1}"));
        var preference = data(get(PREFERENCE));
        assertThat(preference.required("userId").asLong()).isEqualTo(userId);
        assertThat(preference.required("spicyLevel").asInt()).isOne();
        assertThat(preference.required("dietType").asText()).isEqualTo("vegetarian");
        assertThat(preference.required("allergyIds").toString()).isEqualTo("[1]");
        assertThat(preference.at("/foodNames/42").asText()).isEqualTo("西红柿");
        assertThat(preference.at("/flavorTags/1").asText()).isEqualTo("快手菜");
        for (String content : new String[]{"{\"spicyLevel\":4}", "{\"allergyIds\":[99999999]}", "{\"dietType\":\"other\"}"}) {
            mvc.perform(put(PREFERENCE).header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON).content(content))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void rejectsDuplicateAppliancesAndRestoresAfterSoftDelete() throws Exception {
        String item = "{\"appliance\":\"烤箱\",\"brand\":\"示例\",\"model\":\"03\"}";
        long id = data(post(APPLIANCES).contentType(APPLICATION_JSON).content(item)).required("id").asLong();
        mvc.perform(post(APPLIANCES).header(AUTHORIZATION, authorization).contentType(APPLICATION_JSON).content(item))
                .andExpect(status().isConflict());
        var other = mvc.perform(post("/api/v1/auth/dev-login")).andExpect(status().isOk()).andReturn().getResponse();
        String dev = "Bearer " + json.readTree(other.getContentAsByteArray()).at("/data/token").asText();
        mvc.perform(delete(APPLIANCES + "/{id}", id).header(AUTHORIZATION, dev)).andExpect(status().isNotFound());
        data(delete(APPLIANCES + "/{id}", id));
        assertThat(data(get(APPLIANCES)).size()).isZero();
        var restored = data(post(APPLIANCES).contentType(APPLICATION_JSON).content("{\"appliance\":\"烤箱\"}"));
        assertThat(restored.required("id").asLong()).isEqualTo(id);
        assertThat(restored.path("brand").isNull()).isTrue();
    }

    @Test
    void reportsWasteWithinRequestedCalendarMonth() throws Exception {
        for (int offset : new int[]{-1, 0, 1}) {
            jdbc.update("""
                    INSERT INTO inventory_log(inventory_id, user_id, change_type, delta, quantity_after, created_at)
                    VALUES(123, ?, 'EXPIRE', -1, 0, ?)
                    """, userId, today.withDayOfMonth(1).plusMonths(offset).atStartOfDay());
        }
        assertThat(data(get(USER + "/stats")).required("expiredLots").asLong()).isOne();
        mvc.perform(get(USER + "/stats").param("month", "2026-13").header(AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
    }

    @Test
    void combinesExpiringFoodAndYesterdaysLeftoversOncePerDay() throws Exception {
        data(put(REMINDER).contentType(APPLICATION_JSON).content(SUBSCRIBE));
        addFood(42L, 2);
        addFood(1L, -1);
        addFood(5L, 3);
        addLeftover(0, 2);
        addLeftover(-1, 1);
        addLeftover(-2, -1);
        job.run();
        assertThat(data(get(REMINDER)).required("enabled").asBoolean()).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM notification_log WHERE user_id = ? AND send_date = ?",
                String.class, userId, today)).isEqualTo("SENT");
        data(put(REMINDER).contentType(APPLICATION_JSON).content(SUBSCRIBE));
        job.run();
        verify(wechat, times(1)).sendReminder(eq(openid), eq("1份剩菜、西红柿"), anyString());
        assertThat(data(get(REMINDER)).required("enabled").asBoolean()).isTrue();
    }

    @Test
    void leavesSubscriptionUntilNeededAndClearsDeclinedAuthorization() throws Exception {
        data(put(REMINDER).contentType(APPLICATION_JSON).content(SUBSCRIBE));
        job.run();
        assertThat(data(get(REMINDER)).required("enabled").asBoolean()).isTrue();
        when(wechat.sendReminder(eq(openid), contains("份剩菜"), anyString())).thenReturn(43101);
        addLeftover(-1, 0);
        job.run();
        assertThat(data(get(REMINDER)).required("enabled").asBoolean()).isFalse();
        assertThat(jdbc.queryForObject("SELECT error_code FROM notification_log WHERE user_id = ? AND status = 'FAILED'",
                Integer.class, userId)).isEqualTo(43101);
    }

    @Test
    void preservesAuthorizationAfterTransientProviderFailure() throws Exception {
        data(put(REMINDER).contentType(APPLICATION_JSON).content(SUBSCRIBE));
        addFood(1L, 0);
        when(wechat.sendReminder(eq(openid), anyString(), anyString())).thenThrow(new IllegalStateException());
        job.run();
        assertThat(data(get(REMINDER)).required("enabled").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT error_code FROM notification_log WHERE user_id = ? AND status = 'FAILED'",
                Integer.class, userId)).isEqualTo(-1);
        assertThat(data(put(REMINDER).contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                .required("enabled").asBoolean()).isFalse();
    }

    private void addFood(Long foodId, int expiresIn) {
        jdbc.update("INSERT INTO inventory(user_id, food_id, quantity, unit, expire_date) VALUES (?, ?, 2, '个', ?)",
                userId, foodId, today.plusDays(expiresIn));
    }

    private void addLeftover(int created, int expiresIn) {
        var leftover = new Leftover();
        leftover.setUserId(userId);
        leftover.setRecipeId(1L);
        leftover.setDescription("番茄炒鸡蛋半份");
        leftover.setCreatedAt(today.plusDays(created).atStartOfDay());
        leftover.setExpireDate(today.plusDays(expiresIn));
        leftovers.insert(leftover);
    }

    private JsonNode login(String code) throws Exception {
        var response = mvc.perform(post("/api/v1/auth/wx-login").contentType(APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("code", code)))).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).required("data");
    }

    private JsonNode data(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request.header(AUTHORIZATION, authorization)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).required("data");
    }
}
