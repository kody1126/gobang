-- 旧版 user 表不限制手机号唯一。新初始化脚本必须保留已有表和所有账号。
CREATE TABLE `user` (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  password VARCHAR(255) NOT NULL,
  role VARCHAR(20) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  phone VARCHAR(20) DEFAULT NULL,
  create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO `user` (username, password, role, phone) VALUES
  ('first', 'unused', 'USER', '13900000001'),
  ('second', 'unused', 'USER', '13900000001');
