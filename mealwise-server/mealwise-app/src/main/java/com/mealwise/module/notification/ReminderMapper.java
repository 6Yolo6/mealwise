package com.mealwise.module.notification;

import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ReminderMapper {
    record Recipient(Long userId, String openid) {}

    @Select("SELECT expiry_template_id FROM app_user WHERE id = #{userId}")
    String template(Long userId);

    @Update("UPDATE app_user SET expiry_template_id = #{templateId} WHERE id = #{userId} AND openid IS NOT NULL")
    int subscribe(@Param("userId") Long userId, @Param("templateId") String templateId);

    @Update("UPDATE app_user SET expiry_template_id = NULL WHERE id = #{userId} AND expiry_template_id = #{templateId}")
    void consume(@Param("userId") Long userId, @Param("templateId") String templateId);

    @Select("""
            SELECT id AS user_id, openid FROM app_user
            WHERE expiry_template_id = #{templateId} AND openid IS NOT NULL AND id > #{afterId}
            ORDER BY id LIMIT 100
            """)
    List<Recipient> subscribers(@Param("templateId") String templateId, @Param("afterId") long afterId);

    @Insert("""
            INSERT IGNORE INTO notification_log(user_id, send_date, summary, recipe_id)
            SELECT id, #{date}, #{summary}, #{recipeId} FROM app_user WHERE id = #{userId} AND expiry_template_id = #{templateId}
            """)
    int claim(@Param("userId") Long userId, @Param("templateId") String templateId,
              @Param("date") LocalDate date, @Param("summary") String summary, @Param("recipeId") Long recipeId);

    @Update("""
            UPDATE notification_log SET status = #{status}, error_code = #{error}
            WHERE user_id = #{userId} AND send_date = #{date} AND status = 'PENDING'
            """)
    void finish(@Param("userId") Long userId, @Param("date") LocalDate date,
                @Param("status") String status, @Param("error") Integer error);
}
