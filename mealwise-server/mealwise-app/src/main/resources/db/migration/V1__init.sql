CREATE TABLE food_item (
  id            BIGINT       PRIMARY KEY AUTO_INCREMENT COMMENT '食材ID',
  name          VARCHAR(64)  NOT NULL COMMENT '标准名称，如"西红柿"',
  aliases       JSON         COMMENT '别名数组，如["番茄","tomato"]',
  category      VARCHAR(32)  NOT NULL COMMENT '分类：蔬菜/肉类/水产/调味料/主食/奶蛋/其他',
  unit_default  VARCHAR(16)  NOT NULL DEFAULT '克' COMMENT '默认计量单位',
  unit_options  JSON         COMMENT '可选单位列表，如["克","个","斤"]',
  shelf_days    INT          COMMENT '常温保质天数，NULL=不适用',
  fridge_days   INT          COMMENT '冷藏保质天数',
  freeze_days   INT          COMMENT '冷冻保质天数',
  calories_per_100g DECIMAL(7,2) COMMENT '每100g热量(kcal)',
  protein_per_100g  DECIMAL(7,2),
  fat_per_100g      DECIMAL(7,2),
  carb_per_100g     DECIMAL(7,2),
  img_url       VARCHAR(512) COMMENT '食材示意图',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted       TINYINT(1)   NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='食材词典';

CREATE INDEX idx_food_item_name ON food_item(name);

CREATE TABLE inventory (
  id            BIGINT       PRIMARY KEY AUTO_INCREMENT,
  user_id       BIGINT       NOT NULL COMMENT '用户ID',
  food_id       BIGINT       NOT NULL COMMENT '关联 food_item.id',
  quantity      DECIMAL(10,2) NOT NULL COMMENT '当前剩余数量',
  unit          VARCHAR(16)  NOT NULL COMMENT '计量单位',
  storage_type  VARCHAR(16)  NOT NULL DEFAULT 'fridge'
                             COMMENT '存储方式：fresh/fridge/freeze',
  expire_date   DATE         COMMENT '过期日期',
  purchase_date DATE         COMMENT '入库/购买日期',
  purchase_price DECIMAL(8,2) COMMENT '购买价格（元）',
  note          VARCHAR(256) COMMENT '备注',
  status        TINYINT      NOT NULL DEFAULT 1
                             COMMENT '1=正常 2=临期 3=过期 4=已消耗完',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted       TINYINT(1)   NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='用户食材库存';

CREATE INDEX idx_inventory_user   ON inventory(user_id, deleted, status);
CREATE INDEX idx_inventory_expire ON inventory(user_id, expire_date);

CREATE TABLE inventory_log (
  id             BIGINT        PRIMARY KEY AUTO_INCREMENT,
  inventory_id   BIGINT        NOT NULL,
  user_id        BIGINT        NOT NULL,
  change_type    VARCHAR(32)   NOT NULL
                               COMMENT 'ADD/CONSUME/EXPIRE/ADJUST/LEFTOVER_IN',
  delta          DECIMAL(10,2) NOT NULL COMMENT '变动量，负数为消耗',
  quantity_after DECIMAL(10,2) NOT NULL COMMENT '变动后数量',
  ref_type       VARCHAR(32)   COMMENT '来源类型：meal_plan/purchase_item/manual',
  ref_id         BIGINT        COMMENT '来源ID',
  note           VARCHAR(256),
  created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='库存变动流水';

CREATE TABLE recipe (
  id               BIGINT       PRIMARY KEY AUTO_INCREMENT,
  name             VARCHAR(128) NOT NULL COMMENT '菜名',
  description      VARCHAR(512),
  cuisine_type     VARCHAR(32)  COMMENT '菜系：中餐/日料/西餐/东南亚等',
  meal_type        VARCHAR(32)  COMMENT '餐类：早餐/午餐/晚餐/点心',
  cooking_time     INT          COMMENT '烹饪时长（分钟）',
  difficulty       TINYINT      COMMENT '难度 1-5',
  servings         TINYINT      COMMENT '适合几人份',
  tags             JSON         COMMENT '标签数组，如["清淡","下饭","快手菜"]',
  appliance_required JSON       COMMENT '必需设备，如["烤箱"]，空=灶台即可',
  cover_img        VARCHAR(512),
  calorie_total    DECIMAL(8,2) COMMENT '总热量(kcal)',
  source           VARCHAR(32)  NOT NULL DEFAULT 'official'
                                COMMENT 'official/user/import',
  created_by       BIGINT       COMMENT '来源用户ID',
  created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted          TINYINT(1)   NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='菜谱主表';

CREATE TABLE recipe_ingredient (
  id              BIGINT        PRIMARY KEY AUTO_INCREMENT,
  recipe_id       BIGINT        NOT NULL,
  food_id         BIGINT        NOT NULL COMMENT '关联 food_item.id',
  quantity        DECIMAL(10,2) NOT NULL,
  unit            VARCHAR(16)   NOT NULL,
  is_optional     TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否可选食材',
  substitute_ids  JSON          COMMENT '可替换食材ID列表',
  note            VARCHAR(128)  COMMENT '如"切丝""去皮"',
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='菜谱用料明细';

CREATE INDEX idx_ri_recipe ON recipe_ingredient(recipe_id);
CREATE INDEX idx_ri_food   ON recipe_ingredient(food_id);

CREATE TABLE recipe_step (
  id           BIGINT        PRIMARY KEY AUTO_INCREMENT,
  recipe_id    BIGINT        NOT NULL,
  step_no      TINYINT       NOT NULL COMMENT '步骤序号',
  description  VARCHAR(1024) NOT NULL,
  img_url      VARCHAR(512),
  duration_sec INT           COMMENT '该步骤参考时长（秒）',
  created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='菜谱步骤';

CREATE INDEX idx_rs_recipe ON recipe_step(recipe_id, step_no);

CREATE TABLE meal_plan (
  id           BIGINT      PRIMARY KEY AUTO_INCREMENT,
  user_id      BIGINT      NOT NULL,
  plan_date    DATE        NOT NULL COMMENT '计划日期',
  meal_slot    VARCHAR(16) NOT NULL COMMENT 'breakfast/lunch/dinner/snack',
  recipe_id    BIGINT      NOT NULL,
  servings     TINYINT     NOT NULL DEFAULT 1,
  status       VARCHAR(16) NOT NULL DEFAULT 'planned'
                           COMMENT 'planned/cooking/done/skipped',
  started_at   DATETIME    COMMENT '开始烹饪时间',
  finished_at  DATETIME    COMMENT '完成时间',
  note         VARCHAR(256),
  created_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted      TINYINT(1)  NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='备餐方案与执行记录';

CREATE INDEX idx_mp_user_date ON meal_plan(user_id, plan_date, deleted);

CREATE TABLE leftover (
  id             BIGINT      PRIMARY KEY AUTO_INCREMENT,
  user_id        BIGINT      NOT NULL,
  meal_plan_id   BIGINT      COMMENT '来源 meal_plan.id',
  recipe_id      BIGINT      NOT NULL,
  description    VARCHAR(256) NOT NULL COMMENT '描述，如"红烧肉约2块"',
  quantity_desc  VARCHAR(64)  COMMENT '大概份量描述',
  storage_type   VARCHAR(16)  DEFAULT 'fridge',
  expire_date    DATE         COMMENT '预计吃完日期',
  status         VARCHAR(16)  NOT NULL DEFAULT 'active'
                              COMMENT 'active/consumed/discarded',
  consumed_at    DATETIME,
  created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted        TINYINT(1)   NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='剩菜追踪';

CREATE TABLE purchase_list (
  id              BIGINT        PRIMARY KEY AUTO_INCREMENT,
  user_id         BIGINT        NOT NULL,
  title           VARCHAR(128)  COMMENT '清单名，默认"本周采购"',
  status          VARCHAR(16)   NOT NULL DEFAULT 'active'
                                COMMENT 'active/done/archived',
  target_date     DATE          COMMENT '计划采购日期',
  total_est_price DECIMAL(10,2) COMMENT '预估总价',
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted         TINYINT(1)    NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='采购清单';

CREATE TABLE purchase_item (
  id           BIGINT        PRIMARY KEY AUTO_INCREMENT,
  list_id      BIGINT        NOT NULL,
  user_id      BIGINT        NOT NULL,
  food_id      BIGINT        NOT NULL,
  quantity     DECIMAL(10,2) NOT NULL,
  unit         VARCHAR(16)   NOT NULL,
  est_price    DECIMAL(8,2),
  actual_price DECIMAL(8,2),
  is_checked   TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否已购',
  note         VARCHAR(256),
  source       VARCHAR(32)   COMMENT 'manual/recommend/meal_plan',
  created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted      TINYINT(1)    NOT NULL DEFAULT 0
) ENGINE=InnoDB COMMENT='采购清单条目';

CREATE TABLE user_appliance (
  id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
  user_id    BIGINT      NOT NULL,
  appliance  VARCHAR(64) NOT NULL
                         COMMENT '设备名：灶台/微波炉/烤箱/气炸锅/电饭锅/蒸锅/料理机',
  brand      VARCHAR(64),
  model      VARCHAR(64),
  created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted    TINYINT(1)  NOT NULL DEFAULT 0,
  UNIQUE KEY uk_user_appliance (user_id, appliance)
) ENGINE=InnoDB COMMENT='用户家用设备';

CREATE TABLE user_preference (
  id                  BIGINT      PRIMARY KEY AUTO_INCREMENT,
  user_id             BIGINT      NOT NULL UNIQUE,
  spicy_level         TINYINT     NOT NULL DEFAULT 2
                                  COMMENT '0=不辣 1=微辣 2=中辣 3=重辣',
  diet_type           VARCHAR(32) DEFAULT 'normal'
                                  COMMENT 'normal/vegetarian/vegan/halal',
  allergy_ids         JSON        COMMENT '过敏食材 food_item.id 列表',
  dislike_ids         JSON        COMMENT '不喜欢食材 ID 列表',
  flavor_tags         JSON        COMMENT '偏好口味标签，如["清淡","酸甜"]',
  time_budget_min     INT         DEFAULT 30 COMMENT '工作日可用烹饪时长（分钟）',
  time_budget_weekend INT         DEFAULT 60,
  created_at          DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at          DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='用户偏好设置';

CREATE TABLE ai_recognition_log (
  id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
  user_id      BIGINT       NOT NULL,
  img_url      VARCHAR(512) NOT NULL COMMENT 'MinIO 图片路径',
  model_used   VARCHAR(64)  COMMENT '调用的 VLM 模型名',
  raw_response MEDIUMTEXT   COMMENT '模型原始 JSON 响应',
  candidates   JSON         COMMENT '归一化候选列表',
  confirmed    JSON         COMMENT '用户确认列表',
  latency_ms   INT,
  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='AI识别流水';
