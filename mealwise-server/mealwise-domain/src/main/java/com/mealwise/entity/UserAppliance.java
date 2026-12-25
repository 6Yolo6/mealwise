package com.mealwise.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName(value = "user_appliance")
public class UserAppliance {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String appliance;
    private String brand;
    private String model;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer deleted;
}
