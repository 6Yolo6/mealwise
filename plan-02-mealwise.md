# Mealwise（Mealwise）Codex 开发总指令文档 v1.0

> 本文档是面向 Codex AI 编程助手的完整开发任务书。  
> 阅读完本文档后，Codex 应能在无额外提问的情况下直接开始开发工作。

---

## 第一章 产品目标与定位

### 1.1 核心价值主张

「Mealwise」解决的不是「吃什么好吃」，而是「家里有什么、能做什么、别浪费」。

| 维度 | 我们做 | 我们不做 |
|------|--------|---------|
| 切入点 | 食材库存 → 消耗闭环 → 采购清单 | 菜谱内容社区、美食分享 |
| 差异化 | 减少食材浪费、消灭剩菜 | 网红菜谱推荐、外卖导流 |
| AI 角色 | 识别入库 + 约束匹配推荐 | LLM 自由发挥编造菜谱 |
| 用户关系 | 个人/家庭备餐管家 | 达人粉丝关系链 |

### 1.2 产品目标（OKR 层面）

- **O1**：让用户每周打开至少 3 次，核心动作是「查库存」「记录消耗」。
- **O2**：每次买菜前使用采购清单，减少重复购买率 ≥ 30%。
- **O3**：每月食材浪费（过期丢弃）金额下降 ≥ 20%。

### 1.3 目标用户

| 人群 | 核心痛点 |
|------|---------|
| 一人食 / 两人食租客 | 买多了吃不完，不知道剩菜怎么用 |
| 家庭主厨（25-45 岁） | 冰箱一堆东西，每天还在想吃啥 |
| 轻松备餐人群 | 周末备餐，希望系统告诉我买什么、做什么顺序 |

---

## 第二章 用户场景与核心流程

### 2.1 场景一：买菜回来入库

```
用户拍一张菜篮子照片
  → VLM 识别出候选食材列表（带置信度）
  → 别名词典归一化（"西红柿"/"番茄" → food_item.id=42）
  → 用户在确认页勾选/修改数量/单位
  → 写入 inventory 表，扣减已有库存或累加
```

### 2.2 场景二：今晚做什么

```
用户点「给我推荐」
  → 读取当前有效库存（未过期，quantity > 0）
  → 约束求解引擎筛选可做菜谱（覆盖率 ≥ 60%）
  → 按口味标签、时间窗、设备约束排序
  → 返回 Top 3 菜谱 + 缺料清单
  → 用 LLM 生成「今晚推荐语」（话术包装，不编造步骤）
```

### 2.3 场景三：记录做了什么

```
用户选择菜谱并「开始烹饪」
  → 系统显示步骤（结构化 recipe_step 表数据）
  → 完成后「用料已用完」→ 对应 inventory 扣减
  → 若有多余（剩菜）→ 写 leftover 记录
```

### 2.4 场景四：消灭剩菜

```
系统每日推送「昨天还有剩菜没用」
  → 推荐引擎优先把 leftover 作为强制食材约束
  → 推荐能消耗剩菜的菜谱
```

### 2.5 场景五：临期提醒

```
系统每天 08:00 检查 inventory.expire_date ≤ today+2
  → 推送「这些食材快过期了，今晚吃掉吧」
  → 推荐可用这批食材的菜谱
```

---

## 第三章 功能分期

### P0（MVP，第 1-6 周）

| 编号 | 功能 | 说明 |
|------|------|------|
| P0-01 | 食材图片识别入库 | VLM 候选 + 别名归一 + 人工确认 |
| P0-02 | 手动增删改库存 | 列表页增删改，支持扫码（条码/二维码） |
| P0-03 | 库存看板 | 按分类展示，标注临期/过期 |
| P0-04 | 基础菜谱推荐 | 约束求解，仅过滤可做菜谱 |
| P0-05 | 烹饪记录与库存扣减 | 完成烹饪后一键扣减 |
| P0-06 | 临期提醒 | 每日定时推送 |
| P0-07 | 用户注册/登录 | 微信一键登录 |

### P1（第 7-14 周）

| 编号 | 功能 | 说明 |
|------|------|------|
| P1-01 | 剩菜追踪 | 记录剩余份量，优先消耗推荐 |
| P1-02 | 采购清单 | 缺料自动加入，支持超市分类 |
| P1-03 | 家用设备档案 | 记录有无烤箱/气炸锅等，推荐过滤 |
| P1-04 | 口味偏好档案 | 辣度/忌口/饮食习惯 |
| P1-05 | 周计划 | 生成一周 7 天三餐方案 |
| P1-06 | 营养统计 | 每日热量、三大营养素趋势 |
| P1-07 | 菜谱步骤详情页 | 结构化步骤 + 图文 |

### P2（第 15 周以后）

| 编号 | 功能 | 说明 |
|------|------|------|
| P2-01 | 多人家庭共享库存 | 家庭成员共用同一冰箱 |
| P2-02 | 超市对接 | 叮咚/美团买菜 API 采购直通 |
| P2-03 | 语音快速记录 | "加了两个鸡蛋" 语音入库 |
| P2-04 | Web 管理端 | 菜谱内容管理、用户分析 |
| P2-05 | 数据出口 | 饮食周报 PDF 导出 |

---

## 第四章 数据库设计

> 数据库：MySQL 8.0，字符集 utf8mb4，时区 Asia/Shanghai。  
> 命名规范：snake_case，所有表含 `created_at` / `updated_at` / `deleted`（逻辑删除）。

### 4.1 food_item（食材词典）

```sql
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
```

### 4.2 inventory（用户库存）

```sql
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
```

### 4.3 inventory_log（库存变动流水）

```sql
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
```

### 4.4 recipe（菜谱主表）

```sql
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
```

### 4.5 recipe_ingredient（菜谱用料）

```sql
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
```

### 4.6 recipe_step（菜谱步骤）

```sql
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
```

### 4.7 meal_plan（备餐方案与执行记录）

```sql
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
```

### 4.8 leftover（剩菜记录）

```sql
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
```

### 4.9 purchase_list（采购清单头）

```sql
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
```

### 4.10 purchase_item（采购清单条目）

```sql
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
```

### 4.11 user_appliance（家用设备档案）

```sql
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
```

### 4.12 user_preference（用户偏好）

```sql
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
```

### 4.13 ai_recognition_log（AI 识别日志）

```sql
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
```

---

## 第五章 AI 识别链路设计

### 5.1 整体流程

```
用户上传图片
  ↓ [Step 1] 上传图片到 MinIO，记录 img_url
  ↓ [Step 2] 调用 AI 网关 → VLM（Qwen-VL / GLM-4V）
  ↓ [Step 3] 解析 VLM 返回的候选 JSON {name, quantity, unit, confidence}
  ↓ [Step 4] 别名词典归一化 → food_id（未命中时 food_id=null）
  ↓ [Step 5] 返回候选列表给前端，用户在确认页勾选/修改
  ↓ [Step 6] 用户提交确认 → 写 inventory + inventory_log + ai_recognition_log
```

### 5.2 AI 网关设计

```java
// 接口定义
public interface AIGatewayService {
    AIResponse chat(AIRequest request);           // 通用 LLM 对话（话术包装）
    AIResponse vision(AIVisionRequest request);   // 图片理解（食材识别）
}
```

```yaml
# application.yml
ai:
  gateway:
    vision-model: qwen-vl-plus      # 首选视觉模型
    vision-fallback: glm-4v         # 失败时降级
    text-model: deepseek-chat       # 推荐话术包装用
    base-url: https://your-ai-proxy/v1
    api-key: ${AI_API_KEY}
    timeout-ms: 15000
```

模型路由：首选 `vision-model`，超时或报错自动降级到 `vision-fallback`；降级失败返回错误码 `AI_TIMEOUT`，前端提示用户手动输入。

### 5.3 VLM Prompt 模板

```
【系统提示】
你是一个专业的食材识别助手。用户会给你一张食材/食物的照片，
请识别图中所有食材，以 JSON 数组格式输出，不要有任何额外文字。

输出格式示例：
[
  {"name": "西红柿", "quantity": 3, "unit": "个", "confidence": 0.95},
  {"name": "猪肉",   "quantity": 200, "unit": "克", "confidence": 0.82}
]

规则：
1. 只输出能确认的食材，不要猜测。
2. confidence 低于 0.5 的不输出。
3. 数量无法判断时 quantity 填 null。
4. unit 只能是：个/克/斤/毫升/升/片/块/根/把/袋/瓶/盒/颗/头/只。
```

### 5.4 别名词典归一化算法

```java
// FoodNormalizer.java — 命中优先级从高到低
public FoodMatchResult normalize(String rawName) {
    // 1. 精确匹配 food_item.name
    // 2. 精确匹配 food_item.aliases 中任意一项
    // 3. 编辑距离 ≤ 1（Levenshtein）
    // 4. 包含匹配（rawName 包含 food.name 或反之）
    // 5. 均不命中 → MatchType.NONE，前端显示"未识别"
}
// FoodMatchResult { Long foodId; String matchedName; MatchType type; double score; }
// MatchType: EXACT / ALIAS / FUZZY / CONTAIN / NONE
```

### 5.5 前端确认页交互逻辑

- 识别结果以卡片列表展示：食材名（可点击修改）、数量输入框、单位选择、存储方式（常温/冷藏/冷冻）、过期日期（DatePicker）
- 未命中词典的食材标注橙色「未识别」标签，必须手动关联 food_item
- 支持全选/全取消快捷操作
- 提交前校验：数量 > 0，单位不为空
- 提交成功后跳转库存列表页，高亮刚入库的条目

---

## 第六章 推荐引擎设计

### 6.1 设计原则

- 推荐结果必须基于结构化菜谱数据（`recipe` + `recipe_ingredient`），LLM **不得**自行编造步骤或食材。
- LLM 仅负责**话术包装**：将约束求解结果包装成自然语言推荐语。
- 推荐可解释：每个推荐结果附带「为什么推荐」（覆盖食材列表、缺料列表、匹配理由）。

### 6.2 约束求解流程

```
输入：
  userId
  mealSlot（早/午/晚/随机）
  topN（默认 3）

Step 1 — 读取上下文
  inventory_items  = 用户有效库存（status IN(1,2), quantity>0, 未过期）
  leftover_items   = 用户 active 剩菜
  user_pref        = user_preference
  user_appliances  = user_appliance（设备集合）
  time_budget      = 今天是否工作日 → pref.time_budget_min 或 weekend
  forced_food_ids  = leftover_items 对应的 food_id（强制优先约束）

Step 2 — 硬性过滤（不满足则直接排除）
  a. appliance_required ⊆ user_appliances（设备满足）
  b. recipe.cooking_time ≤ time_budget
  c. recipe 不含 user_pref.allergy_ids 中的食材
  d. recipe 不含 user_pref.dislike_ids 中的食材（is_optional=false 的用料）
  e. diet_type 兼容（如 vegetarian 过滤含肉菜谱）

Step 3 — 覆盖率计算
  对每道通过硬过滤的菜谱：
    required_ingredients = recipe_ingredient WHERE recipe_id=x AND is_optional=0
    covered = required_ingredients 中 food_id 在 inventory_items 中且 quantity 足够的数量
    coverage_rate = covered / count(required_ingredients)
    missing_items = required_ingredients - covered（缺料列表）

Step 4 — 评分排序
  score = coverage_rate * 0.5
        + leftover_bonus * 0.3   # 包含强制 forced_food_ids 的菜谱加分
        + tag_match_score * 0.15 # recipe.tags ∩ user_pref.flavor_tags
        + freshness_bonus * 0.05 # 优先消耗临期食材

Step 5 — 取 Top N，构建 RecommendResult
  RecommendResult {
    recipe_id, recipe_name, coverage_rate,
    missing_items[{food_id, food_name, quantity, unit}],
    score, match_reason_tags[]
  }

Step 6 — LLM 话术包装（非阻塞，可并行）
  Prompt：
    "根据以下推荐结果，用 50 字以内、轻松口语化的中文生成一句今晚推荐语：
     菜名：{name}，可用食材：{covered_names}，
     差一点的食材：{missing_names}，口味标签：{tags}"
  LLM 只输出推荐语，步骤由 recipe_step 表提供，绝不由 LLM 生成。
```

### 6.3 剩菜消耗优先逻辑

- 每次推荐前，先查询 `leftover` 表中 `status='active'` 的记录。
- 将剩菜的 `recipe_id` 对应菜谱中用到的食材作为 `forced_food_ids`，在 Step 4 中给予 `leftover_bonus=1` 加权（强制提前）。
- 若存在 active 剩菜，推荐结果顶部插入「消灭剩菜」专区卡片。

### 6.4 临期提醒触发逻辑

```java
// ExpireReminderJob.java — Quartz/Spring Scheduler，每天 08:00 执行
void run() {
    List<Inventory> soonExpire = inventoryMapper.selectSoonExpire(today, today.plusDays(2));
    for (UserGroup group : groupByUser(soonExpire)) {
        // 1. 推送微信订阅消息（临期食材列表）
        // 2. 触发推荐引擎，附 forced_food_ids = soonExpire food_ids
        // 3. 写入 notification_log
    }
}
```

---

## 第七章 后端 API 接口清单

> 基础路径：`/api/v1`  
> 鉴权：JWT Bearer Token（微信登录换取）  
> 统一响应格式：`{"code": 0, "msg": "ok", "data": {...}}`  
> 错误码：`10001` 参数错误，`10002` 未登录，`10003` 无权限，`20001` AI 超时，`20002` 食材未命中词典

### 7.1 用户 & 偏好

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| POST | `/auth/wx-login` | 微信登录 | `{code}` | `{token, userId, isNewUser}` |
| GET  | `/user/profile` | 获取个人信息 | — | `{userId, nickname, avatarUrl}` |
| GET  | `/user/preference` | 获取偏好 | — | `UserPreference` |
| PUT  | `/user/preference` | 更新偏好 | `UserPreferenceDTO` | `UserPreference` |
| GET  | `/user/appliances` | 获取设备列表 | — | `List<UserAppliance>` |
| POST | `/user/appliances` | 添加设备 | `{appliance, brand?, model?}` | `UserAppliance` |
| DELETE | `/user/appliances/{id}` | 删除设备 | — | `{}` |

### 7.2 食材词典

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/food-items` | 搜索/列出食材 | `?keyword&category&page&size` | `Page<FoodItem>` |
| GET  | `/food-items/{id}` | 食材详情 | — | `FoodItem` |
| POST | `/food-items` | 新增食材（管理端） | `FoodItemDTO` | `FoodItem` |
| PUT  | `/food-items/{id}` | 更新食材（管理端） | `FoodItemDTO` | `FoodItem` |

### 7.3 库存管理

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/inventory` | 库存列表 | `?status&category&page&size` | `Page<InventoryVO>` |
| POST | `/inventory` | 手动新增库存 | `InventoryAddDTO` | `Inventory` |
| PUT  | `/inventory/{id}` | 修改库存条目 | `InventoryUpdateDTO` | `Inventory` |
| DELETE | `/inventory/{id}` | 删除库存条目 | — | `{}` |
| POST | `/inventory/batch` | 批量新增（确认页提交） | `List<InventoryAddDTO>` | `List<Inventory>` |
| GET  | `/inventory/expiring` | 临期食材列表 | `?days=2` | `List<InventoryVO>` |
| GET  | `/inventory/logs` | 变动流水 | `?inventoryId&page&size` | `Page<InventoryLog>` |

**InventoryAddDTO 字段：**

```json
{
  "foodId": 42,
  "quantity": 3,
  "unit": "个",
  "storageType": "fridge",
  "expireDate": "2026-12-15",
  "purchaseDate": "2026-12-09",
  "purchasePrice": 5.5,
  "note": ""
}
```

### 7.4 AI 识别

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| POST | `/ai/recognize` | 上传图片识别食材 | `multipart/form-data: file` | `{logId, candidates: [{foodId?, name, quantity?, unit, confidence, matchType}]}` |
| POST | `/ai/recognize/{logId}/confirm` | 确认识别结果入库 | `{confirmed: List<InventoryAddDTO>}` | `{added: List<Inventory>}` |

### 7.5 菜谱

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/recipes` | 搜索菜谱 | `?keyword&mealType&tag&page&size` | `Page<RecipeVO>` |
| GET  | `/recipes/{id}` | 菜谱详情（含步骤） | — | `RecipeDetailVO` |
| POST | `/recipes` | 新增菜谱（管理端） | `RecipeDTO` | `Recipe` |
| PUT  | `/recipes/{id}` | 更新菜谱（管理端） | `RecipeDTO` | `Recipe` |
| GET  | `/recipes/{id}/ingredients` | 用料明细 | — | `List<RecipeIngredientVO>` |

### 7.6 推荐

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/recommend` | 获取菜谱推荐 | `?mealSlot&topN=3` | `List<RecommendResultVO>` |
| POST | `/recommend/week-plan` | 生成一周计划 | `{startDate, preferences?}` | `List<MealPlan>` |

**RecommendResultVO 字段：**

```json
{
  "recipeId": 10,
  "recipeName": "番茄炒鸡蛋",
  "coverImg": "https://...",
  "cookingTime": 15,
  "coverageRate": 0.9,
  "missingItems": [{"foodId": 5, "foodName": "盐", "quantity": 5, "unit": "克"}],
  "matchReasonTags": ["消耗临期西红柿", "快手菜", "符合口味偏好"],
  "llmSuggestion": "今晚来道番茄炒蛋吧，冰箱里的西红柿快到期了，20分钟搞定！"
}
```

### 7.7 备餐计划

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/meal-plans` | 查询计划列表 | `?startDate&endDate` | `List<MealPlanVO>` |
| POST | `/meal-plans` | 创建计划 | `MealPlanDTO` | `MealPlan` |
| PUT  | `/meal-plans/{id}/status` | 更新状态（开始/完成/跳过） | `{status, leftoverDesc?}` | `MealPlan` |
| DELETE | `/meal-plans/{id}` | 删除计划 | — | `{}` |

当 `status=done` 时，后端自动：
1. 按 `recipe_ingredient` 扣减库存，写 `inventory_log`（change_type=CONSUME）
2. 若 `leftoverDesc` 不为空，写 `leftover` 记录

### 7.8 剩菜

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/leftovers` | 剩菜列表 | `?status=active` | `List<Leftover>` |
| POST | `/leftovers` | 手动记录剩菜 | `LeftoverDTO` | `Leftover` |
| PUT  | `/leftovers/{id}/consume` | 标记已消耗 | — | `Leftover` |
| PUT  | `/leftovers/{id}/discard` | 标记已丢弃 | — | `Leftover` |

### 7.9 采购清单

| 方法 | 路径 | 描述 | 入参 | 出参 |
|------|------|------|------|------|
| GET  | `/purchase-lists` | 清单列表 | `?status=active` | `List<PurchaseListVO>` |
| POST | `/purchase-lists` | 创建清单 | `{title?, targetDate?}` | `PurchaseList` |
| POST | `/purchase-lists/{listId}/items` | 添加条目 | `PurchaseItemDTO` | `PurchaseItem` |
| PUT  | `/purchase-lists/{listId}/items/{itemId}` | 更新条目（勾选/改量） | `{isChecked?, quantity?}` | `PurchaseItem` |
| DELETE | `/purchase-lists/{listId}/items/{itemId}` | 删除条目 | — | `{}` |
| POST | `/purchase-lists/{listId}/import-to-inventory` | 已购清单一键入库 | — | `List<Inventory>` |
| POST | `/purchase-lists/from-recommend` | 从推荐缺料生成清单 | `{recipeIds: [10, 12]}` | `PurchaseList` |

---

## 第八章 前端页面清单与交互逻辑

> 主入口：微信小程序（uni-app + Vue 3）  
> 底部 Tab：首页 / 库存 / 推荐 / 采购 / 我的

### 8.1 页面清单

| 页面 | 路径 | 核心功能 |
|------|------|---------|
| 首页 | `/pages/home/index` | 临期预警横幅、剩菜提醒卡、今日推荐快捷入口 |
| 库存列表 | `/pages/inventory/list` | 按分类 Tab 展示、搜索、临期高亮、批量操作 |
| 库存新增 | `/pages/inventory/add` | 手动填写表单 |
| 图片识别 | `/pages/inventory/scan` | 拍照/选图、等待识别、候选确认 |
| 识别确认 | `/pages/inventory/confirm` | 识别结果卡片列表，勾选/修改/提交 |
| 推荐首页 | `/pages/recommend/index` | 推荐卡片列表、筛选（早/午/晚）、刷新 |
| 菜谱详情 | `/pages/recipe/detail` | 步骤轮播、用料清单、缺料提示、开始烹饪按钮 |
| 烹饪中 | `/pages/recipe/cooking` | 步骤 Step 组件、计时器、完成/记录剩菜 |
| 剩菜列表 | `/pages/leftover/list` | 剩菜卡片、已消耗/丢弃操作 |
| 采购清单 | `/pages/purchase/list` | 分类分组、勾选、一键入库 |
| 周计划 | `/pages/plan/week` | 7 天日历格、每格显示三餐安排 |
| 我的 | `/pages/profile/index` | 偏好设置、设备管理、统计数据 |
| 偏好设置 | `/pages/profile/preference` | 辣度滑块、饮食类型、忌口食材 |
| 设备管理 | `/pages/profile/appliances` | 设备列表、添加/删除 |
| 营养统计 | `/pages/profile/nutrition` | 折线图（近 7 天热量），P1 功能 |

### 8.2 关键交互逻辑

**图片识别流程（scan → confirm → list）**

```
1. 用户点「拍照入库」→ 进入 /pages/inventory/scan
2. 调用 wx.chooseMedia 或 wx.scanCode 获取图片
3. 调用 POST /api/v1/ai/recognize（multipart），展示 Loading
4. 识别成功 → 携带 logId + candidates 跳转到 /pages/inventory/confirm
5. 识别超时（>15s）或 AI_TIMEOUT → Toast 提示"识别超时，请手动输入" → 跳手动新增页
6. confirm 页：用户操作完毕点「确认入库」→ 调用 POST /ai/recognize/{logId}/confirm
7. 成功后跳回 /pages/inventory/list，列表滚动至刚入库条目
```

**推荐 → 烹饪 → 完成闭环**

```
1. recommend/index 拉取 GET /recommend?mealSlot=dinner&topN=3
2. 点击推荐卡 → recipe/detail（展示步骤、用料、缺料）
3. 点「开始烹饪」→ 调用 PUT /meal-plans/{id}/status {status:'cooking'}
   若无 meal_plan，先 POST /meal-plans 创建
4. cooking 页展示分步骤，支持上一步/下一步，底部计时器
5. 最后一步完成 → 弹窗「有剩菜吗？」→ 填写描述（可选）
6. 点「完成」→ PUT /meal-plans/{id}/status {status:'done', leftoverDesc?}
7. 后端扣减库存，前端弹出「已扣减食材」确认提示，返回首页
```

**采购清单分类分组**

- 按 `food_item.category` 自动分组（蔬菜 / 肉类 / 水产 / 调味料等）
- 每个分组可折叠
- 顶部显示「预估总价 ¥XX」
- 点「从推荐补货」→ 选择菜谱 → 调用 `/purchase-lists/from-recommend`
- 全部勾选后点「入库」→ 调用 `/import-to-inventory`，跳至库存列表

### 8.3 Web 管理端（P2，Vue 3 + Vite + TypeScript）

| 页面模块 | 功能 |
|---------|------|
| 食材词典管理 | 增删改食材，编辑别名 JSON，上传图片 |
| 菜谱管理 | 增删改菜谱，编辑用料和步骤，拖拽排序步骤 |
| 用户管理 | 查看用户列表、偏好概览（脱敏） |
| 数据看板 | 活跃用户数、识别次数、推荐点击率、浪费率趋势 |

---


---

## AI 服务层规范（统一适配器架构）

> 本章适用于所有 AI 能力调用（视觉识别、文本生成、结构化输出）。禁止在业务代码中直接调用任何 AI SDK 或 HTTP 客户端；所有调用必须通过 `AiGatewayService` 接口。

### 模型支持矩阵

| 模式 | 配置值 | 说明 |
|------|--------|------|
| 云端 API | `openai-compat` | 任何兼容 OpenAI `/v1/chat/completions` 的服务（Qwen、DeepSeek、GLM、Together、Groq 等） |
| OpenAI Responses API | `openai-responses` | 使用 `/v1/responses` 端点，支持流式、工具调用、多轮状态管理 |
| 本地推理 | `ollama` | Ollama 本地部署（如 `qwen2.5-vl:7b`、`deepseek-r1:8b`） |
| 本地推理 | `vllm` | vLLM OpenAI 兼容服务，适合自建 GPU 推理 |
| 本地推理 | `lm-studio` | LM Studio 本地服务器（OpenAI 兼容接口） |

### 配置结构（application.yml）

```yaml
ai:
  provider: openai-compat          # openai-compat | openai-responses | ollama | vllm | lm-studio
  base-url: ${AI_BASE_URL:https://dashscope.aliyuncs.com/compatible-mode/v1}
  api-key: ${AI_API_KEY:}          # 本地模式留空即可
  vision-model: ${AI_VISION_MODEL:qwen-vl-plus}
  text-model: ${AI_TEXT_MODEL:qwen-plus}
  timeout-ms: 30000
  max-retries: 2
  # Responses API 专用（provider=openai-responses 时生效）
  responses:
    store: true                    # 是否在服务端保留对话状态
    truncation: auto
  # 本地模式覆盖示例（Ollama）
  # provider: ollama
  # base-url: http://localhost:11434/v1
  # api-key: ollama
  # vision-model: qwen2.5-vl:7b
  # text-model: deepseek-r1:8b
```

### 核心接口定义

```java
// com.{project}.ai.AiGatewayService
public interface AiGatewayService {

    /**
     * 结构化视觉识别（图片 → JSON）
     * 失败重试 max-retries 次；超出后返回 AiResult.failure()
     */
    AiResult<JsonNode> vision(VisionRequest request);

    /**
     * 文本生成（仅用于话术包装、解释文案，禁止用于业务逻辑决策）
     */
    AiResult<String> chat(ChatRequest request);

    /**
     * Responses API 多轮对话（provider=openai-responses 时有效；其他模式降级为无状态 chat）
     */
    AiResult<ResponsesReply> respond(ResponsesRequest request);
}
```

```java
// com.{project}.ai.VisionRequest
public record VisionRequest(
    String imageUrl,       // MinIO presigned URL 或 base64 data URI
    String systemPrompt,
    String userPrompt,
    JsonSchema outputSchema // 强制 JSON Schema 约束
) {}

// com.{project}.ai.ResponsesRequest
public record ResponsesRequest(
    String previousResponseId,  // null = 新对话；非 null = 续接 Responses API 状态
    String input,
    List<Tool> tools            // 可选工具定义
) {}
```

### 路由与降级规则

```
请求进入 AiGatewayService
  ├─ provider = openai-responses
  │    └─ POST {base-url}/v1/responses   (Responses API)
  │         失败 → 自动降级为 openai-compat /v1/chat/completions
  ├─ provider = openai-compat / vllm / lm-studio
  │    └─ POST {base-url}/v1/chat/completions
  └─ provider = ollama
       └─ POST {base-url}/v1/chat/completions  (Ollama OpenAI 兼容层)

所有路径：
  JSON Schema 校验输出 → 失败重试（≤ max-retries）→ 仍失败 → AiResult.failure(code=AI_PARSE_ERROR)
  超时 → AiResult.failure(code=AI_TIMEOUT)
  前端收到 failure → 展示「AI 识别失败，请手动填写」，不阻断流程
```

### 成本与配额控制

| 策略 | 实现 |
|------|------|
| 内容哈希缓存 | SHA-256(输入内容) 存 `ai_cache` 表，30 天内相同内容不重复计费 |
| 分层识别 | 纯文字走 `text-model`；含图片才走 `vision-model` |
| 免费层限额 | Redis 计数器 `ai:quota:{userId}:{yyyyMMdd}`，超出返回 429 提示升级 Pro |
| 本地模式无限额 | `provider = ollama/vllm/lm-studio` 时跳过配额检查 |

### 环境变量速查

| 变量 | 默认值 | 说明 |
|------|--------|------|
| `AI_PROVIDER` | `openai-compat` | 覆盖 `ai.provider` |
| `AI_BASE_URL` | 阿里云 DashScope 兼容地址 | 本地 Ollama 改为 `http://localhost:11434/v1` |
| `AI_API_KEY` | 无 | 本地模式填任意非空字符串（如 `ollama`） |
| `AI_VISION_MODEL` | `qwen-vl-plus` | Ollama 示例：`qwen2.5-vl:7b` |
| `AI_TEXT_MODEL` | `qwen-plus` | Ollama 示例：`deepseek-r1:8b` |

---

## 第九章 技术栈规范

### 9.1 后端

| 层 | 技术 | 版本 / 说明 |
|----|------|------------|
| 框架 | Spring Boot | 3.x |
| ORM | MyBatis-Plus | 3.5.x，Mapper + Service 层分离 |
| 数据库 | MySQL | 8.0，连接池 HikariCP |
| 缓存 | Redis | 7.x，via Spring Data Redis + Lettuce |
| 对象存储 | MinIO | 自建，SDK `io.minio:minio` |
| 定时任务 | Spring Scheduler | 临期提醒、库存状态刷新 |
| AI 调用 | 自封装 `AIGatewayService` | OpenAI 兼容接口，支持多模型路由 |
| 鉴权 | JWT + Spring Security | 无状态，Token 存 Redis 黑名单 |
| 日志 | Logback + JSON 格式 | ELK 友好 |
| 构建 | Maven 3.9+ | 多模块结构 |
| Java | 21 | 使用 Record 和虚拟线程（AI 调用） |

### 9.2 前端（小程序）

| 层 | 技术 | 说明 |
|----|------|------|
| 框架 | uni-app + Vue 3 | Composition API |
| 状态管理 | Pinia | 按页面模块拆分 store |
| HTTP | uni-request 封装 | 统一拦截器（Token 注入、错误处理） |
| UI 组件 | uni-ui + 自定义组件 | 不引入重型 UI 库 |
| 图表 | ucharts | 营养统计折线图（P1） |
| 类型 | TypeScript（.vue SFC） | strict mode |

### 9.3 Web 管理端（P2）

| 层 | 技术 |
|----|------|
| 框架 | Vue 3 + Vite 5 + TypeScript |
| UI | Element Plus |
| 状态 | Pinia |
| HTTP | Axios |
| 路由 | Vue Router 4 |
| 图表 | ECharts 5 |

### 9.4 基础设施

| 组件 | 说明 |
|------|------|
| 容器 | Docker + Docker Compose（本地开发） |
| 反向代理 | Nginx（小程序需 HTTPS + 域名备案） |
| CI/CD | GitHub Actions → Docker Hub → 服务器 |
| 监控 | Spring Actuator + Prometheus + Grafana |
| 微信服务 | 微信小程序订阅消息（临期提醒推送） |

---

## 第十章 目录结构

### 10.1 后端（mealwise-server）

```
mealwise-server/
├── src/main/java/com/mealwise/
│   ├── MealwiseApplication.java
│   ├── common/
│   │   ├── result/          # R<T>, ErrorCode
│   │   ├── exception/       # GlobalExceptionHandler
│   │   └── util/            # DateUtil, JsonUtil
│   ├── config/
│   │   ├── SecurityConfig.java
│   │   ├── MinioConfig.java
│   │   ├── RedisConfig.java
│   │   └── AIGatewayConfig.java
│   ├── ai/
│   │   ├── AIGatewayService.java       # 接口
│   │   ├── OpenAICompatibleGateway.java # 实现
│   │   ├── FoodNormalizer.java
│   │   └── dto/                        # AIRequest, AIVisionRequest, AIResponse
│   ├── module/
│   │   ├── auth/            # WxLoginController, JwtService
│   │   ├── user/            # UserController, UserService, UserPreferenceService
│   │   ├── food/            # FoodItemController, FoodItemService, FoodItemMapper
│   │   ├── inventory/       # InventoryController, InventoryService, InventoryMapper
│   │   │                    # InventoryLogService, ExpireReminderJob
│   │   ├── recipe/          # RecipeController, RecipeService, RecipeMapper
│   │   │                    # RecipeIngredientMapper, RecipeStepMapper
│   │   ├── recommend/       # RecommendController, RecommendEngine, RecommendResult
│   │   ├── mealplan/        # MealPlanController, MealPlanService
│   │   ├── leftover/        # LeftoverController, LeftoverService
│   │   └── purchase/        # PurchaseListController, PurchaseListService
│   └── entity/              # 所有 @TableName 实体类（与表一一对应）
├── src/main/resources/
│   ├── application.yml
│   ├── application-dev.yml
│   ├── application-prod.yml
│   ├── mapper/              # XML Mapper 文件
│   └── db/migration/        # Flyway SQL 脚本 V1__init.sql, V2__...
└── pom.xml
```

### 10.2 前端小程序（mealwise-miniapp）

```
mealwise-miniapp/
├── src/
│   ├── pages/
│   │   ├── home/
│   │   ├── inventory/       # list, add, scan, confirm
│   │   ├── recommend/       # index
│   │   ├── recipe/          # detail, cooking
│   │   ├── leftover/        # list
│   │   ├── purchase/        # list
│   │   ├── plan/            # week
│   │   └── profile/         # index, preference, appliances, nutrition
│   ├── store/               # Pinia stores（inventory, recipe, recommend, user）
│   ├── api/                 # 按模块拆分 API 请求函数
│   ├── components/          # 通用组件（FoodCard, RecipeCard, IngredientItem 等）
│   ├── utils/               # request.ts, format.ts
│   └── App.vue
├── manifest.json
├── pages.json
└── package.json
```

---

## 第十一章 编码规范

### 11.1 后端

- **包命名**：`com.mealwise.module.<模块名>.<Controller|Service|Mapper|DTO|VO>`
- **实体类**：使用 `@Data @TableName` MyBatis-Plus 注解，不写 get/set（Lombok）
- **DTO/VO 分离**：DTO 用于接收请求（含校验注解），VO 用于返回响应
- **Service 层**：接口 + 实现类，实现类加 `@Service @Transactional(rollbackFor=Exception.class)`
- **Controller**：只做参数接收和 `R<T>` 包装，不写业务逻辑
- **错误处理**：自定义 `BizException(ErrorCode)` + `@RestControllerAdvice` 全局处理
- **日志**：使用 `@Slf4j`，禁止 `System.out.println`
- **SQL**：简单 CRUD 用 MyBatis-Plus 内置方法；复杂查询写 XML Mapper
- **数据库迁移**：所有 DDL 变更通过 Flyway 脚本管理，不直接改表

### 11.2 前端

- **组件命名**：PascalCase（`RecipeCard.vue`），页面文件夹用 kebab-case（`inventory/list.vue`）
- **API 层**：每个模块一个文件（`api/inventory.ts`），函数命名 `getXxx / createXxx / updateXxx / deleteXxx`
- **类型定义**：统一放 `types/` 目录，接口名加 `I` 前缀（`IInventoryItem`）
- **Store**：每个 store 只管理本模块状态，不直接调用其他 store 的 action
- **错误处理**：所有 API 调用加 try-catch，Toast 展示用户可读信息
- **注释**：复杂业务逻辑加中文注释，简单 CRUD 不需要

---

## 第十二章 非功能要求

| 类别 | 要求 |
|------|------|
| **性能** | API P99 ≤ 500ms（AI 接口除外）；AI 识别 ≤ 15s（含重试），超时走降级 |
| **可用性** | 服务可用率 ≥ 99.5%；AI 网关不可用不影响库存/推荐基础功能 |
| **安全** | 所有接口鉴权；用户只能访问自己数据（userId 强校验）；图片上传限制类型（jpg/png/webp）和大小（≤ 10MB） |
| **数据一致性** | 库存扣减操作在事务内完成（inventory + inventory_log 同事务） |
| **扩展性** | AI 模型可通过配置文件切换，不改代码；新增菜谱无需改推荐引擎代码 |
| **可观测性** | 关键操作（AI 识别、推荐生成、库存扣减）写入结构化日志，包含 traceId |
| **兼容性** | 小程序支持微信基础库 ≥ 3.0；后端 JDK 21 |
| **存储** | MinIO 图片 Bucket 权限：ai-recognition（私有，URL 预签名）、recipe-covers（公开读） |
| **临期判断** | 临期定义：`expire_date - today ≤ 2 天`；过期定义：`expire_date < today`；每天 00:30 跑一次状态刷新 Job |
| **浪费统计** | 每次 `change_type=EXPIRE` 的 `inventory_log` 记录均计入浪费统计，可按月汇总展示在「我的」页 |

---

## 第十三章 第一天启动清单

> Codex 拿到本文档后，第一天按以下顺序执行：

1. 创建 Git 仓库，初始化 `mealwise-server`（Spring Boot 3 Maven 多模块）和 `mealwise-miniapp`（uni-app Vue 3 TypeScript）目录结构。
2. 在 `mealwise-server` 中配置 `pom.xml`，引入 MyBatis-Plus、MySQL Driver、Redis、MinIO SDK、Spring Security、JWT、Flyway、Lombok 依赖。
3. 编写 Flyway 初始迁移脚本 `V1__init.sql`，包含本文档第四章全部建表 SQL。
4. 生成所有实体类（`entity/`），字段与表设计一一对应，加 Lombok + MyBatis-Plus 注解。
5. 实现 `AIGatewayConfig` + `OpenAICompatibleGateway`，读取 `application.yml` 中的模型配置，支持 vision 和 chat 两种调用。
6. 实现 `FoodNormalizer` 中的别名归一化逻辑（精确/别名/模糊/包含四级匹配）。
7. 实现 `POST /ai/recognize` 接口：上传图片到 MinIO → 调 VLM → 解析候选 → 归一化 → 写 `ai_recognition_log` → 返回候选列表。
8. 实现库存 CRUD 接口（第 7.3 节），确保批量入库（`/inventory/batch`）在事务内完成并写 `inventory_log`。
9. 实现 `RecommendEngine` 约束求解逻辑（第六章 Step 1-5），单元测试覆盖：有库存场景、无库存场景、剩菜优先场景、临期优先场景。
10. 搭建 `mealwise-miniapp` 底部 Tab 框架，完成「库存列表页」和「图片识别确认页」的前端交互，对接第 7 步和第 8 步后端接口，跑通「拍照→识别→确认→入库」完整链路。
