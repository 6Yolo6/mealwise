CREATE INDEX idx_purchase_list_user ON purchase_list(user_id, deleted, status, id);
CREATE INDEX idx_purchase_item_list ON purchase_item(list_id, user_id, deleted, id);
