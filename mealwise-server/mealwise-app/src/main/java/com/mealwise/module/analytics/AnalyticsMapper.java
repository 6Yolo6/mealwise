package com.mealwise.module.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AnalyticsMapper {
    record MealNutritionRow(
            Long mealPlanId,
            LocalDate planDate,
            String mealSlot,
            Long recipeId,
            String recipeName,
            Integer planServings,
            Integer recipeServings,
            BigDecimal recipeCalorieTotal,
            String foodName,
            BigDecimal ingredientQty,
            String ingredientUnit,
            BigDecimal caloriesPer100g,
            BigDecimal proteinPer100g,
            BigDecimal fatPer100g,
            BigDecimal carbPer100g
    ) {}

    record WeeklyMealRow(
            LocalDate planDate,
            String mealSlot,
            String recipeName,
            Integer servings,
            String status
    ) {}

    record InventoryPeriodStats(
            long addedLots,
            long consumedLots,
            long expiredLots
    ) {}

    record AdminUserRow(
            Long userId,
            String nickname,
            String avatarUrl,
            boolean wechatLinked,
            LocalDateTime createdAt,
            LocalDateTime lastLoginAt,
            String dietType,
            Integer spicyLevel,
            String flavorTagsJson,
            Integer timeBudgetMin,
            long applianceCount,
            long inventoryCount,
            long mealsCookedCount
    ) {}

    record MonthWasteRow(
            String month,
            long addedLots,
            long consumedLots,
            long expiredLots
    ) {}

    record DayCountRow(
            String day,
            long count
    ) {}

    @Insert("INSERT INTO analytics_event (user_id, event_type, recipe_id) VALUES (#{userId}, #{eventType}, #{recipeId})")
    int insertEvent(@Param("userId") Long userId, @Param("eventType") String eventType, @Param("recipeId") Long recipeId);

    @Select("""
            SELECT mp.id AS meal_plan_id, mp.plan_date, mp.meal_slot, mp.recipe_id, r.name AS recipe_name,
                   mp.servings AS plan_servings, COALESCE(r.servings, 1) AS recipe_servings,
                   r.calorie_total AS recipe_calorie_total,
                   fi.name AS food_name, ri.quantity AS ingredient_qty, ri.unit AS ingredient_unit,
                   fi.calories_per_100g, fi.protein_per_100g, fi.fat_per_100g, fi.carb_per_100g
            FROM meal_plan mp
            JOIN recipe r ON r.id = mp.recipe_id
            LEFT JOIN recipe_ingredient ri ON ri.recipe_id = r.id
            LEFT JOIN food_item fi ON fi.id = ri.food_id
            WHERE mp.user_id = #{userId} AND mp.deleted = 0 AND mp.status = 'done'
              AND mp.plan_date BETWEEN #{startDate} AND #{endDate}
            ORDER BY mp.plan_date ASC, mp.id ASC
            """)
    List<MealNutritionRow> completedMealNutrition(@Param("userId") Long userId,
                                                  @Param("startDate") LocalDate startDate,
                                                  @Param("endDate") LocalDate endDate);

    @Select("""
            SELECT mp.plan_date, mp.meal_slot, r.name AS recipe_name, mp.servings, mp.status
            FROM meal_plan mp
            JOIN recipe r ON r.id = mp.recipe_id
            WHERE mp.user_id = #{userId} AND mp.deleted = 0
              AND mp.plan_date BETWEEN #{startDate} AND #{endDate}
            ORDER BY mp.plan_date ASC, FIELD(mp.meal_slot, 'breakfast', 'lunch', 'dinner', 'snack'), mp.id ASC
            """)
    List<WeeklyMealRow> weeklyMeals(@Param("userId") Long userId,
                                    @Param("startDate") LocalDate startDate,
                                    @Param("endDate") LocalDate endDate);

    @Select("""
            SELECT
              COALESCE(SUM(CASE WHEN change_type = 'ADD' THEN 1 ELSE 0 END), 0) AS added_lots,
              COALESCE(SUM(CASE WHEN change_type = 'CONSUME' THEN 1 ELSE 0 END), 0) AS consumed_lots,
              COALESCE(SUM(CASE WHEN change_type = 'EXPIRE' THEN 1 ELSE 0 END), 0) AS expired_lots
            FROM inventory_log
            WHERE user_id = #{ownerId} AND created_at >= #{start} AND created_at < #{end}
            """)
    InventoryPeriodStats inventoryPeriodStats(@Param("ownerId") Long ownerId,
                                              @Param("start") LocalDateTime start,
                                              @Param("end") LocalDateTime end);

    @Select("""
            SELECT u.id AS user_id, u.nickname, u.avatar_url, (u.openid IS NOT NULL) AS wechat_linked,
                   u.created_at, u.last_login_at,
                   COALESCE(p.diet_type, 'normal') AS diet_type,
                   COALESCE(p.spicy_level, 2) AS spicy_level,
                   CAST(p.flavor_tags AS CHAR) AS flavor_tags_json,
                   COALESCE(p.time_budget_min, 30) AS time_budget_min,
                   (SELECT COUNT(*) FROM user_appliance ua WHERE ua.user_id = u.id AND ua.deleted = 0) AS appliance_count,
                   (SELECT COUNT(*) FROM inventory inv WHERE inv.user_id = u.id AND inv.deleted = 0 AND inv.status IN (1, 2)) AS inventory_count,
                   (SELECT COUNT(*) FROM meal_plan mp WHERE mp.user_id = u.id AND mp.deleted = 0 AND mp.status = 'done') AS meals_cooked_count
            FROM app_user u
            LEFT JOIN user_preference p ON p.user_id = u.id
            WHERE (#{keyword} IS NULL OR #{keyword} = '' OR LOCATE(LOWER(#{keyword}), LOWER(u.nickname)) > 0 OR CAST(u.id AS CHAR) = #{keyword})
            ORDER BY u.id ASC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<AdminUserRow> adminUsers(@Param("keyword") String keyword, @Param("size") int size, @Param("offset") int offset);

    @Select("""
            SELECT COUNT(*)
            FROM app_user u
            WHERE (#{keyword} IS NULL OR #{keyword} = '' OR LOCATE(LOWER(#{keyword}), LOWER(u.nickname)) > 0 OR CAST(u.id AS CHAR) = #{keyword})
            """)
    long countAdminUsers(@Param("keyword") String keyword);

    @Select("SELECT COUNT(*) FROM app_user")
    long totalUsers();

    @Select("""
            SELECT COUNT(DISTINCT uid) FROM (
              SELECT id AS uid FROM app_user WHERE last_login_at >= #{since}
              UNION
              SELECT user_id AS uid FROM inventory_log WHERE created_at >= #{since}
              UNION
              SELECT user_id AS uid FROM ai_recognition_log WHERE created_at >= #{since}
              UNION
              SELECT user_id AS uid FROM meal_plan WHERE created_at >= #{since}
              UNION
              SELECT user_id AS uid FROM analytics_event WHERE created_at >= #{since}
            ) active_union
            """)
    long activeUsersSince(@Param("since") LocalDateTime since);

    @Select("SELECT COUNT(*) FROM ai_recognition_log")
    long totalRecognitions();

    @Select("SELECT COUNT(*) FROM recipe WHERE deleted = 0")
    long totalRecipes();

    @Select("SELECT COUNT(*) FROM food_item WHERE deleted = 0")
    long totalFoodItems();

    @Select("SELECT COUNT(*) FROM analytics_event WHERE event_type = #{eventType}")
    long countEvents(@Param("eventType") String eventType);

    @Select("""
            SELECT DATE_FORMAT(created_at, '%Y-%m') AS month,
                   COALESCE(SUM(CASE WHEN change_type = 'ADD' THEN 1 ELSE 0 END), 0) AS added_lots,
                   COALESCE(SUM(CASE WHEN change_type = 'CONSUME' THEN 1 ELSE 0 END), 0) AS consumed_lots,
                   COALESCE(SUM(CASE WHEN change_type = 'EXPIRE' THEN 1 ELSE 0 END), 0) AS expired_lots
            FROM inventory_log
            WHERE created_at >= #{since}
            GROUP BY DATE_FORMAT(created_at, '%Y-%m')
            ORDER BY month ASC
            """)
    List<MonthWasteRow> monthlyWaste(@Param("since") LocalDateTime since);

    @Select("""
            SELECT DATE_FORMAT(created_at, '%Y-%m-%d') AS day, COUNT(*) AS count
            FROM ai_recognition_log
            WHERE created_at >= #{since}
            GROUP BY DATE_FORMAT(created_at, '%Y-%m-%d')
            ORDER BY day ASC
            """)
    List<DayCountRow> dailyRecognitions(@Param("since") LocalDateTime since);
}
