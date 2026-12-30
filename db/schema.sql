-- =============================================================
-- im-platform 数据库初始化脚本
-- 适用：MySQL 8.0+
-- 执行：mysql -h127.0.0.1 -P3306 -uroot -p < db/schema.sql
-- 说明：
--   1. 主键由应用层雪花算法生成（MyBatis-Plus ASSIGN_ID），不使用 AUTO_INCREMENT。
--   2. 不使用外键，关系一致性由应用层保证。
--   3. seed.sql 通过环境变量 MYSQL_DATABASE 替换默认库名 im_platform。
--   4. 脚本手工执行；已执行过的脚本只增不改，后续变更追加到 db/upgrade/。
-- =============================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `im_platform`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE `im_platform`;

-- -------------------------------------------------------------
-- 用户：认证信息归业务系统，这里只保存展示资料与业务映射
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_user` (
  `id` bigint unsigned NOT NULL COMMENT '用户 ID（雪花）',
  `external_user_id` varchar(64) NOT NULL COMMENT '业务系统用户标识（唯一）',
  `nickname` varchar(32) NOT NULL DEFAULT '' COMMENT '昵称',
  `avatar_url` varchar(512) DEFAULT NULL COMMENT '头像 URL，由业务系统同步',
  `signature` varchar(128) NOT NULL DEFAULT '' COMMENT '个性签名',
  `status` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '状态：0-正常，1-禁用',
  `is_deleted` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_external_user_id` (`external_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户';

-- -------------------------------------------------------------
-- 好友申请
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_friend_request` (
  `id` bigint unsigned NOT NULL COMMENT '申请 ID（雪花）',
  `from_user_id` bigint unsigned NOT NULL COMMENT '申请方用户 ID',
  `to_user_id` bigint unsigned NOT NULL COMMENT '接收方用户 ID',
  `apply_message` varchar(128) NOT NULL DEFAULT '' COMMENT '申请附言',
  `status` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '状态：0-待处理，1-已同意，2-已拒绝',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_from_user_id_to_user_id` (`from_user_id`, `to_user_id`),
  KEY `idx_to_user_id_status` (`to_user_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='好友申请';

-- -------------------------------------------------------------
-- 好友关系（双向两行：A->B 与 B->A）
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_friendship` (
  `id` bigint unsigned NOT NULL COMMENT '关系 ID（雪花）',
  `user_id` bigint unsigned NOT NULL COMMENT '用户 ID',
  `friend_id` bigint unsigned NOT NULL COMMENT '好友用户 ID',
  `remark` varchar(32) NOT NULL DEFAULT '' COMMENT '好友备注',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id_friend_id` (`user_id`, `friend_id`),
  KEY `idx_friend_id` (`friend_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='好友关系';

-- -------------------------------------------------------------
-- 群
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_chat_group` (
  `id` bigint unsigned NOT NULL COMMENT '群 ID（雪花）',
  `name` varchar(64) NOT NULL COMMENT '群名称',
  `avatar_file_id` bigint unsigned DEFAULT NULL COMMENT '群头像媒体 ID',
  `owner_id` bigint unsigned NOT NULL COMMENT '群主用户 ID',
  `member_count` int unsigned NOT NULL DEFAULT 0 COMMENT '成员数量（冗余）',
  `is_deleted` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已解散',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_owner_id` (`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群';

-- -------------------------------------------------------------
-- 群成员
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_group_member` (
  `id` bigint unsigned NOT NULL COMMENT '成员记录 ID（雪花）',
  `group_id` bigint unsigned NOT NULL COMMENT '群 ID',
  `user_id` bigint unsigned NOT NULL COMMENT '用户 ID',
  `role` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '角色：0-普通成员，1-群主',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_group_id_user_id` (`group_id`, `user_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群成员';

-- -------------------------------------------------------------
-- 会话：conversation_key 单聊 S:{minUserId}:{maxUserId}，群聊 G:{groupId}
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_conversation` (
  `id` bigint unsigned NOT NULL COMMENT '会话 ID（雪花）',
  `conversation_key` varchar(64) NOT NULL COMMENT '会话唯一键：S:{小ID}:{大ID} 或 G:{群ID}',
  `type` tinyint unsigned NOT NULL COMMENT '会话类型：1-单聊，2-群聊',
  `group_id` bigint unsigned DEFAULT NULL COMMENT '群 ID（群聊时非空）',
  `user1_id` bigint unsigned DEFAULT NULL COMMENT '单聊用户 1（较小 ID）',
  `user2_id` bigint unsigned DEFAULT NULL COMMENT '单聊用户 2（较大 ID）',
  `last_seq` bigint unsigned NOT NULL DEFAULT 0 COMMENT '会话内最新消息序号',
  `last_message_id` bigint unsigned DEFAULT NULL COMMENT '最后一条消息 ID',
  `last_message_time` datetime(3) DEFAULT NULL COMMENT '最后一条消息时间',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_conversation_key` (`conversation_key`),
  KEY `idx_group_id` (`group_id`),
  KEY `idx_last_message_time` (`last_message_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会话';

-- -------------------------------------------------------------
-- 会话成员与已读位点：join_seq 为入会话时的 last_seq，入群前历史不计未读
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_conversation_member` (
  `id` bigint unsigned NOT NULL COMMENT '记录 ID（雪花）',
  `conversation_id` bigint unsigned NOT NULL COMMENT '会话 ID',
  `user_id` bigint unsigned NOT NULL COMMENT '用户 ID',
  `last_read_seq` bigint unsigned NOT NULL DEFAULT 0 COMMENT '最后已读消息序号',
  `join_seq` bigint unsigned NOT NULL DEFAULT 0 COMMENT '加入会话时的会话序号',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_conversation_id_user_id` (`conversation_id`, `user_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会话成员';

-- -------------------------------------------------------------
-- 消息：content 为 JSON 文本；type 1-文本 2-图片 3-语音 4-系统（服务端生成）
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_message` (
  `id` bigint unsigned NOT NULL COMMENT '消息 ID（雪花）',
  `conversation_id` bigint unsigned NOT NULL COMMENT '会话 ID',
  `seq` bigint unsigned NOT NULL COMMENT '会话内单调递增序号',
  `sender_id` bigint unsigned NOT NULL COMMENT '发送者用户 ID；系统消息为 0',
  `type` tinyint unsigned NOT NULL COMMENT '消息类型：1-文本，2-图片，3-语音，4-系统',
  `content` text NOT NULL COMMENT '消息内容 JSON',
  `client_msg_id` varchar(64) DEFAULT NULL COMMENT '客户端消息 ID（幂等），系统消息为 NULL',
  `status` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '状态：0-正常',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_conversation_id_seq` (`conversation_id`, `seq`),
  UNIQUE KEY `uk_sender_id_client_msg_id_conversation_id` (`sender_id`, `client_msg_id`, `conversation_id`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='消息';

-- -------------------------------------------------------------
-- 媒体文件：conversation_id 用于下载判权（聊天媒体必填，群头像可空）
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_media_file` (
  `id` bigint unsigned NOT NULL COMMENT '文件 ID（雪花）',
  `conversation_id` bigint unsigned DEFAULT NULL COMMENT '所属会话 ID',
  `file_key` varchar(255) NOT NULL COMMENT 'MinIO 对象 key（唯一）',
  `original_name` varchar(255) NOT NULL DEFAULT '' COMMENT '原始文件名',
  `mime_type` varchar(100) NOT NULL COMMENT 'MIME 类型',
  `size_bytes` bigint unsigned NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
  `duration_ms` int unsigned NOT NULL DEFAULT 0 COMMENT '语音时长（毫秒），图片为 0',
  `width` int unsigned NOT NULL DEFAULT 0 COMMENT '图片宽度，非图片为 0',
  `height` int unsigned NOT NULL DEFAULT 0 COMMENT '图片高度，非图片为 0',
  `uploader_id` bigint unsigned NOT NULL COMMENT '上传者用户 ID',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_key` (`file_key`),
  KEY `idx_uploader_id` (`uploader_id`),
  KEY `idx_conversation_id` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='媒体文件';

-- -------------------------------------------------------------
-- Webhook 事件 outbox：与业务写操作同事务写入，多实例按 SKIP LOCKED 领取
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `im_event_outbox` (
  `id` bigint unsigned NOT NULL COMMENT '主键（雪花）',
  `event_id` varchar(64) NOT NULL COMMENT '事件 ID（唯一）',
  `event_type` varchar(64) NOT NULL COMMENT '事件类型',
  `payload` text NOT NULL COMMENT '事件信封 JSON',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/SENDING/RETRY/SENT/FAILED',
  `retry_count` int unsigned NOT NULL DEFAULT 0 COMMENT '已失败次数',
  `next_retry_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '下次重试时间',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_status_next_retry` (`status`, `next_retry_at`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Webhook 事件 outbox';
