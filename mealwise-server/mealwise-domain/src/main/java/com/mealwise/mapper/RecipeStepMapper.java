package com.mealwise.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mealwise.entity.RecipeStep;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RecipeStepMapper extends BaseMapper<RecipeStep> {
}
