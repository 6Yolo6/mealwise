CREATE TABLE kitchen_household (
    owner_id BIGINT PRIMARY KEY,
    name VARCHAR(32) NOT NULL,
    invite_hash BINARY(32) UNIQUE,
    invite_until DATETIME,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (owner_id) REFERENCES app_user(id)
) ENGINE=InnoDB;

CREATE TABLE kitchen_member (
    user_id BIGINT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    joined_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES app_user(id),
    FOREIGN KEY (owner_id) REFERENCES kitchen_household(owner_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_inventory_log_owner_date ON inventory_log(user_id,created_at);
