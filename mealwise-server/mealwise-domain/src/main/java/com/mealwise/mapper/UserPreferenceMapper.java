package com.mealwise.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mealwise.entity.UserPreference;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserPreferenceMapper extends BaseMapper<UserPreference> {
}
