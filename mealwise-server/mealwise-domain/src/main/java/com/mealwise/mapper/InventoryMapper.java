package com.mealwise.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mealwise.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {
}
