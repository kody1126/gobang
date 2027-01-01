-- MySQL 客户端执行下列两条语句。Spring 初始化本地 H2 时忽略这两行注释。
/*!40100 CREATE DATABASE IF NOT EXISTS gobang_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci */;
/*!40100 USE gobang_db */;

-- 重复初始化只创建缺失的表，保留已有账号和棋局。
CREATE TABLE IF NOT EXISTS `user` (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  password VARCHAR(255) NOT NULL,
  role VARCHAR(20) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  phone VARCHAR(20) DEFAULT NULL UNIQUE,
  create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS game_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  board_state TEXT NOT NULL,
  current_player VARCHAR(10) NOT NULL,
  save_time BIGINT NOT NULL,
  user_id BIGINT,
  FOREIGN KEY (user_id) REFERENCES `user`(id)
);
