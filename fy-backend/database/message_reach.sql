-- 提醒触达观测（P4 optional）
-- 可重复执行

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS message_event (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    message_id  BIGINT      NOT NULL COMMENT '消息ID',
    user_id     BIGINT      NOT NULL COMMENT '消息归属人',
    event_type  VARCHAR(16) NOT NULL COMMENT 'EXPOSE-列表曝光 READ-已读',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_message_event (message_id, event_type),
    KEY idx_user_time (user_id, create_time)
) COMMENT '站内消息行为事件';

CREATE TABLE IF NOT EXISTS message_reach_daily (
    stat_date   DATE PRIMARY KEY COMMENT '统计日期',
    sent        INT NOT NULL DEFAULT 0 COMMENT '提醒发送数',
    exposed     INT NOT NULL DEFAULT 0 COMMENT '列表曝光数',
    read_cnt    INT NOT NULL DEFAULT 0 COMMENT '已读数',
    converted   INT NOT NULL DEFAULT 0 COMMENT '提醒后24小时内完成学习任务的人数',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) COMMENT '提醒触达日报';
