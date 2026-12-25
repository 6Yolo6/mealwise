package com.mealwise.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mealwise.entity.Recipe;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RecipeMapper extends BaseMapper<Recipe> {
}
