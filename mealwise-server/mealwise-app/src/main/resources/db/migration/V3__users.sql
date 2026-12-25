CREATE TABLE app_user (
  id                 BIGINT       PRIMARY KEY AUTO_INCREMENT,
  openid             VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin UNIQUE,
  nickname           VARCHAR(64)  NOT NULL DEFAULT '厨房主理人',
  avatar_url         VARCHAR(512),
  expiry_template_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin,
  created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_login_at      DATETIME,
  INDEX idx_expiry_subscribers (expiry_template_id, id)
) ENGINE=InnoDB COMMENT='微信用户及单次临期提醒订阅';

INSERT INTO app_user(id, nickname) VALUES (1, '体验主厨');

CREATE TABLE notification_log (
  id             BIGINT       PRIMARY KEY AUTO_INCREMENT,
  user_id        BIGINT       NOT NULL,
  send_date      DATE         NOT NULL,
  summary        VARCHAR(512) NOT NULL,
  recipe_id      BIGINT,
  status         VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
  error_code     INT,
  created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_daily_reminder (user_id, send_date)
) ENGINE=InnoDB COMMENT='临期和剩菜提醒投递记录';

CREATE INDEX idx_log_user_change_date ON inventory_log (user_id, change_type, created_at);
