package com.mealwise.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mealwise.entity.RecipeIngredient;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RecipeIngredientMapper extends BaseMapper<RecipeIngredient> {
}
