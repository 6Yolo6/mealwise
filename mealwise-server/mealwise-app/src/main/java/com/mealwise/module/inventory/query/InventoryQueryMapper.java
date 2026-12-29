package com.mealwise.module.inventory.query;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.module.inventory.InventoryOverview;
import com.mealwise.module.inventory.InventoryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface InventoryQueryMapper {
    InventoryOverview overview(@Param("userId") Long userId, @Param("today") LocalDate today,
                               @Param("soon") LocalDate soon);

    Page<InventoryVO> pageForUser(Page<InventoryVO> page, @Param("userId") Long userId,
                                  @Param("status") Integer status, @Param("category") String category,
                                  @Param("keyword") String keyword, @Param("today") LocalDate today,
                                  @Param("soon") LocalDate soon);

    List<InventoryVO> expiring(@Param("userId") Long userId, @Param("today") LocalDate today,
                               @Param("soon") LocalDate soon, @Param("endDate") LocalDate endDate);

    int refreshStatuses(@Param("today") LocalDate today, @Param("soon") LocalDate soon);
}
