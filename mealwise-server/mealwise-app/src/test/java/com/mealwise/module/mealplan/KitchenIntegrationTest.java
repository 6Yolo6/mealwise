package com.mealwise.module.mealplan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.module.auth.LoginService;
import com.mealwise.module.family.HouseholdService;
import com.mealwise.module.inventory.InventoryAddDTO;
import com.mealwise.module.inventory.InventoryService;
import com.mealwise.module.recommend.RecommendResultVO;
import com.mealwise.module.recommend.RecommendService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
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

@EnabledIfEnvironmentVariable(named = "MEALWISE_INTEGRATION", matches = "true")
@SpringBootTest
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class KitchenIntegrationTest {
    private static final String PLANS = "/api/v1/meal-plans";
    private static final String LEFTOVERS = "/api/v1/leftovers";
    private static final String WEEK = "/api/v1/recommend/week-plan";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Clock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired LoginService login;
    @Autowired InventoryService inventory;
    @Autowired RecommendService recommend;
    @Autowired HouseholdService households;

    private final List<Long> users = new ArrayList<>();
    private String auth;
    private Long userId;
    private LocalDate today;

    private LoginService.LoginResult user() {
        var result = login.wechat("kitchen-test-" + UUID.randomUUID());
        users.add(result.userId());
        return result;
    }

    @BeforeEach
    void setup() {
        var account = user();
        userId = account.userId();
        auth = "Bearer " + account.token();
        today = LocalDate.now(clock);
    }

    @AfterEach
    void clearFixtures() {
        for (var id : users) {
            jdbc.update("DELETE FROM kitchen_member WHERE user_id=?", id);
            jdbc.update("DELETE FROM kitchen_household WHERE owner_id=?", id);
            jdbc.update("DELETE FROM inventory_log WHERE user_id=?", id);
            jdbc.update("DELETE FROM inventory WHERE user_id=?", id);
            jdbc.update("DELETE FROM leftover WHERE user_id=?", id);
            jdbc.update("DELETE FROM meal_plan WHERE user_id=?", id);
            jdbc.update("DELETE FROM user_preference WHERE user_id=?", id);
            jdbc.update("DELETE FROM recipe WHERE source='user' AND created_by=?", id);
            jdbc.update("DELETE FROM app_user WHERE id=? AND openid LIKE 'kitchen-test-%'", id);
        }
    }

    @Test
    void searchesScopesAndScalesIngredientsAndReadsSteps() throws Exception {
        var other = user();
        jdbc.update("INSERT INTO recipe(name,source,created_by) VALUES ('私人午餐','user',?)", other.userId());
        var privateId = jdbc.queryForObject("SELECT id FROM recipe WHERE created_by=?", Long.class, other.userId());
        assertThat(data(get("/api/v1/recipes").param("keyword", "私人午餐")).path("total").asInt()).isZero();
        mvc.perform(get("/api/v1/recipes/{id}", privateId).header(AUTHORIZATION, auth)).andExpect(status().isNotFound());
        var matches = data(get("/api/v1/recipes").param("keyword", "蛋").param("tag", "清淡")
                .param("mealType", "breakfast").param("size", "1"));
        assertThat(matches.at("/records/0/name").asText()).isEqualTo("水煮蛋");
        stock(userId, 42, "0.5", "个", today);
        var detail = data(get("/api/v1/recipes/1").param("servings", "1"));
        assertThat(detail.path("name").asText()).isEqualTo("番茄炒鸡蛋");
        assertThat(detail.path("steps").findValuesAsText("stepNo")).containsExactly("1", "2", "3", "4");
        assertThat(detail.at("/steps/3/imgUrl").asText()).endsWith("/1.webp");
        assertThat(detail.at("/ingredients/0/quantity").decimalValue()).isEqualByComparingTo("1");
        assertThat(detail.at("/ingredients/0/missingQuantity").decimalValue()).isEqualByComparingTo("0.5");
        assertThat(data(get("/api/v1/recipes/1/ingredients").param("servings", "1"))).isEqualTo(detail.path("ingredients"));
        var batch = data(get("/api/v1/recipes/ingredients").param("ids", "1,3,1," + privateId));
        assertThat(batch.size()).isEqualTo(2);
        assertThat(batch.path("1")).isEqualTo(data(get("/api/v1/recipes/1/ingredients")));
        assertThat(batch.path("3")).isEqualTo(data(get("/api/v1/recipes/3/ingredients")));
    }

    @Test
    void canOfferOneShortfallWithoutRelaxingAllergiesOrDefaultCoverage() throws Exception {
        stock(userId, 42, "2", "个", today);
        String endpoint = "/api/v1/recommend";
        assertThat(data(get(endpoint))).isEmpty();
        var near = data(get(endpoint).param("includeNearMatches", "true"));
        assertThat(near.findValuesAsText("recipeId")).containsExactlyInAnyOrder("1", "3");
        data(put("/api/v1/user/preference").contentType(APPLICATION_JSON).content("{\"allergyIds\":[1]}"));
        assertThat(data(get(endpoint).param("includeNearMatches", "true")).findValuesAsText("recipeId"))
                .containsExactly("3");
    }

    @Test
    void consumesSharedStockInExpiryOrderAndCreatesOnePersonalLeftoverOnConcurrentRetries() throws Exception {
        var owner = user();
        households.create(owner.userId(), "测试厨房");
        households.join(userId, households.invite(owner.userId()).code());
        var late = stock(owner.userId(), 1, "3", "个", today.plusDays(4));
        var early = stock(owner.userId(), 1, "1", "个", today);
        stock(owner.userId(), 42, "2", "个", today.plusDays(1));
        var salt = stock(owner.userId(), 5, "5", "克", today.plusDays(10));
        assertThat(recommend.recommendForReminder(userId, Set.of(42L))).extracting(RecommendResultVO::recipeId)
                .containsExactly(1L);
        long id = createPlan(1, 2);
        data(change(id, "cooking"));
        var ready = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var calls = List.of(1, 2).stream().map(ignored -> executor.submit(() -> {
                ready.await();
                return data(done(id, today.plusDays(1)));
            })).toList();
            ready.countDown();
            for (var call : calls) {
                assertThat(call.get(10, TimeUnit.SECONDS).path("status").asText()).isEqualTo("done");
            }
        }
        assertThat(quantity(early)).isZero();
        assertThat(quantity(late)).isEqualByComparingTo("2");
        assertThat(quantity(salt)).isEqualByComparingTo("5");
        assertThat(jdbc.queryForObject("SELECT status FROM inventory WHERE id=?", Integer.class, early)).isEqualTo(4);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM inventory_log WHERE user_id=? AND ref_type='meal_plan' AND ref_id=?
                AND change_type='CONSUME' AND delta<0 AND quantity_after>=0
                """, Integer.class, owner.userId(), id)).isEqualTo(3);
        var active = data(get(LEFTOVERS));
        assertThat(active.size()).isOne();
        assertThat(active.at("/0/mealPlanId").asLong()).isEqualTo(id);
        assertThat(active.at("/0/quantityDesc").asText()).isEqualTo("半碗");
        assertThat(data(get(PLANS)).at("/0/status").asText()).isEqualTo("done");
        mvc.perform(delete(PLANS + "/{id}", id).header(AUTHORIZATION, auth)).andExpect(status().isConflict());
        mvc.perform(get(PLANS + "/{id}", id).header(AUTHORIZATION, "Bearer " + owner.token())).andExpect(status().isNotFound());
        mvc.perform(put(LEFTOVERS + "/{id}/consume", active.at("/0/id").asLong())
                .header(AUTHORIZATION, "Bearer " + owner.token())).andExpect(status().isNotFound());
    }

    @Test
    void shortageAndFailedLeftoverRollBackStockAndLogs() throws Exception {
        long id = createPlan(1, 1);
        var tomato = stock(userId, 42, "1", "个", today);
        stock(userId, 1, "20", "克", today);
        stock(userId, 1, "2", "个", today.minusDays(1));
        data(change(id, "cooking"));
        mvc.perform(change(id, "done").header(AUTHORIZATION, auth)).andExpect(status().isConflict());
        assertThat(quantity(tomato)).isEqualByComparingTo("1");
        var egg = stock(userId, 1, "1", "个", today);
        mvc.perform(done(id, today.minusDays(1)).header(AUTHORIZATION, auth)).andExpect(status().isBadRequest());
        assertThat(quantity(tomato)).isEqualByComparingTo("1");
        assertThat(quantity(egg)).isEqualByComparingTo("1");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM inventory_log WHERE user_id=? AND change_type='CONSUME'",
                Integer.class, userId)).isZero();
        assertThat(data(get(PLANS + "/{id}", id)).path("status").asText()).isEqualTo("cooking");
        data(change(id, "done"));
        assertThat(quantity(egg)).isZero();
        assertThat(quantity(tomato)).isZero();
    }

    @Test
    void manuallyTracksConsumesAndDiscardsAndRefusesOverwrites() throws Exception {
        for (var action : List.of("consume", "discard")) {
            var row = data(post(LEFTOVERS).contentType(APPLICATION_JSON)
                    .content("""
                            {"recipeId":1,"description":"炒蛋","quantityDesc":"一碟"}
                            """));
            long id = row.path("id").asLong();
            data(put(LEFTOVERS + "/{id}/" + action, id));
            var expected = action.equals("consume") ? "consumed" : "discarded";
            assertThat(data(get(LEFTOVERS).param("status", expected)).at("/0/id").asLong()).isEqualTo(id);
            if (action.equals("consume")) {
                mvc.perform(put(LEFTOVERS + "/{id}/discard", id).header(AUTHORIZATION, auth)).andExpect(status().isConflict());
            }
        }
        assertThat(data(get(LEFTOVERS)).isEmpty()).isTrue();
    }

    @Test
    void fillsTwentyOneSlotsIdempotentlyAndPreservesExistingMealsAndDiet() throws Exception {
        var first = createPlan(5, 2);
        data(change(first, "skipped"));
        jdbc.update("INSERT INTO user_preference(user_id,diet_type) VALUES (?,'vegan')", userId);
        var body = "{\"startDate\":\"" + today + "\",\"preferences\":{\"servings\":3}}";
        var week = data(post(WEEK).contentType(APPLICATION_JSON).content(body));
        assertThat(week.size()).isEqualTo(21);
        assertThat(week.findValuesAsText("recipeId")).doesNotContain("1", "2", "4");
        assertThat(week.at("/0/servings").asInt()).isEqualTo(3);
        assertThat(week.at("/2/id").asLong()).isEqualTo(first);
        assertThat(week.at("/2/status").asText()).isEqualTo("skipped");
        assertThat(week.at("/20/planDate").asText()).isEqualTo(today.plusDays(6).toString());
        assertThat(data(post(WEEK).contentType(APPLICATION_JSON).content(body)).findValuesAsText("id"))
                .containsExactlyElementsOf(week.findValuesAsText("id"));
        data(delete(PLANS + "/{id}", first));
        assertThat(data(get(PLANS)).size()).isEqualTo(20);
        assertThat(data(post(WEEK).contentType(APPLICATION_JSON).content(body)).size()).isEqualTo(21);
    }

    private long stock(Long owner, long foodId, String quantity, String unit, LocalDate expiry) {
        var input = new InventoryAddDTO(foodId, new BigDecimal(quantity), unit, "fridge", expiry, today, null, null);
        return inventory.addBatch(owner, List.of(input)).getFirst().getId();
    }

    private BigDecimal quantity(long id) {
        return jdbc.queryForObject("SELECT quantity FROM inventory WHERE id=?", BigDecimal.class, id);
    }

    private long createPlan(int recipeId, int servings) throws Exception {
        return data(post(PLANS).contentType(APPLICATION_JSON).content("""
                {"recipeId":%d,"servings":%d,"mealSlot":"dinner","planDate":"%s"}
                """.formatted(recipeId, servings, today))).path("id").asLong();
    }

    private MockHttpServletRequestBuilder change(long id, String state) {
        return put(PLANS + "/{id}/status", id).contentType(APPLICATION_JSON).content("{\"status\":\"" + state + "\"}");
    }

    private MockHttpServletRequestBuilder done(long id, LocalDate expiry) {
        return put(PLANS + "/{id}/status", id).contentType(APPLICATION_JSON).content("""
                {"status":"done","leftoverDesc":"番茄炒蛋","quantityDesc":"半碗","expireDate":"%s"}
                """.formatted(expiry));
    }

    private JsonNode data(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request.header(AUTHORIZATION, auth)).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("data");
    }
}
