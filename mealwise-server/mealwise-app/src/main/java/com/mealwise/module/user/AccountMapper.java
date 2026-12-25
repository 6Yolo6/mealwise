package com.mealwise.module.user;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AccountMapper {
    @Select("SELECT id AS user_id, nickname, avatar_url, openid IS NOT NULL AS wechat_linked FROM app_user WHERE id = #{userId}")
    UserProfileVO profile(Long userId);

    @Select("SELECT id FROM app_user WHERE id = #{userId} FOR UPDATE")
    Long lock(Long userId);

    @Insert("INSERT IGNORE INTO app_user (openid, last_login_at) VALUES (#{openid}, CURRENT_TIMESTAMP)")
    int register(String openid);

    @Select("SELECT id FROM app_user WHERE openid = #{openid} FOR UPDATE")
    Long findByOpenid(String openid);

    @Update("UPDATE app_user SET last_login_at = CURRENT_TIMESTAMP WHERE id = #{userId}")
    void recordLogin(Long userId);

    @Update("""
            UPDATE user_appliance SET deleted = 0, brand = #{brand}, model = #{model}, created_at = CURRENT_TIMESTAMP
            WHERE user_id = #{userId} AND appliance = #{name} AND deleted = 1
            """)
    int restoreAppliance(@Param("userId") Long userId, @Param("name") String name,
                         @Param("brand") String brand, @Param("model") String model);
}
