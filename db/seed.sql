-- =============================================================
-- 联调种子数据（可选）：两个演示用户
-- 执行：mysql -h127.0.0.1 -P3306 -uroot -p im_platform < db/seed.sql
-- =============================================================

USE `im_platform`;

INSERT INTO `im_user` (`id`, `external_user_id`, `nickname`, `avatar_url`, `signature`, `status`, `is_deleted`)
VALUES (1, 'seed-user-a', 'Alice', NULL, '', 0, 0),
       (2, 'seed-user-b', 'Bob', NULL, '', 0, 0)
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`);
