UPDATE recipe SET cover_img = CONCAT('/static/recipes/', id, '.webp') WHERE id BETWEEN 1 AND 5 AND cover_img IS NULL;
UPDATE recipe SET description = '炒出番茄的酸甜汁水，再裹上松软的鸡蛋。' WHERE id = 1;
UPDATE recipe SET description = '黄瓜保留一点脆度，鸡蛋炒到刚好凝固。', meal_type = '午餐' WHERE id = 2;
UPDATE recipe SET description = '用番茄自然的鲜酸衬托豆腐的清甜。' WHERE id = 3;
UPDATE recipe SET description = '冷水下锅，煮一颗蛋黄完全凝固的早餐蛋。', meal_type = '早餐' WHERE id = 4;
UPDATE recipe SET description = '土豆丝冲去多余淀粉，和青椒一起快炒。', meal_type = '晚餐' WHERE id = 5;

INSERT INTO recipe_step (recipe_id, step_no, description, img_url, duration_sec) VALUES
(1, 1, '番茄洗净，去蒂切成小块。鸡蛋打入碗中，搅至蛋清和蛋黄混合均匀。', '/static/veg.png', 240),
(1, 2, '不粘锅中火预热，倒入蛋液。边缘凝固后用锅铲轻推成块，盛出备用。', '/static/egg.png', 180),
(1, 3, '原锅放入番茄，加两勺清水，翻炒至果肉变软、汤汁变浓。', '/static/veg.png', 300),
(1, 4, '倒回鸡蛋，翻炒至完全熟透、裹满番茄汁。按口味加少许盐，装盘。', '/static/recipes/1.webp', 180),
(2, 1, '黄瓜洗净去两端，斜切成片。鸡蛋磕入碗中，打散备用。', '/static/veg.png', 180),
(2, 2, '不粘锅预热后倒入蛋液，用锅铲轻推，炒成大块后盛出。', '/static/egg.png', 180),
(2, 3, '黄瓜片下锅翻炒至颜色变深，倒回鸡蛋炒至熟透。可加少许盐调味。', '/static/recipes/2.webp', 240),
(3, 1, '番茄洗净去蒂，切成小丁。豆腐切成两厘米见方的小块。', '/static/veg.png', 300),
(3, 2, '番茄丁放入汤锅，加少量水，用勺背轻压，煮至番茄出汁。', '/static/veg.png', 300),
(3, 3, '加入两碗清水煮开。沿锅边放入豆腐，转小火煮至豆腐热透。', '/static/other.png', 540),
(3, 4, '关火，盛入汤碗。喜欢葱香的话，撒上洗净切碎的小葱。', '/static/recipes/3.webp', 60),
(4, 1, '取一枚蛋壳完整的鸡蛋，轻放入锅中，加冷水没过鸡蛋两厘米。', '/static/egg.png', 60),
(4, 2, '中火加热至水沸腾，转小火保持微沸。', '/static/egg.png', 120),
(4, 3, '继续煮约九分钟，确保蛋白和蛋黄都凝固。捞出稍晾凉，剥壳食用。', '/static/recipes/4.webp', 540),
(5, 1, '土豆洗净去皮，切成粗细均匀的细丝。放入清水冲洗至水变清，捞出沥干。', '/static/veg.png', 480),
(5, 2, '青椒洗净去蒂、去籽，切成与土豆丝相近的细丝。', '/static/veg.png', 180),
(5, 3, '不粘锅预热后放土豆丝，沿锅边少量加水，持续翻炒至断生。', '/static/veg.png', 360),
(5, 4, '加入青椒丝翻炒至两种食材都熟透，趁热盛盘。', '/static/recipes/5.webp', 180);

CREATE INDEX idx_leftover_user_status ON leftover(user_id, deleted, status, expire_date);
CREATE INDEX idx_inventory_cooking ON inventory(user_id, deleted, food_id, id);
