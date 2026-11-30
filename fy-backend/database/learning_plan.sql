-- AI 学习计划（P4-1）
-- 可重复执行

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS ai_learning_plan (
    id            BIGINT PRIMARY KEY COMMENT '计划ID（雪花）',
    user_id       BIGINT       NOT NULL COMMENT '学员ID',
    course_id     BIGINT       NOT NULL COMMENT '课程ID',
    title         VARCHAR(100) NOT NULL COMMENT '计划标题',
    days          INT          NOT NULL COMMENT '计划天数',
    daily_minutes INT          NOT NULL COMMENT '每天学习分钟数',
    start_date    DATE         NOT NULL COMMENT '开始日期',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1-进行中 2-已完成 3-已放弃',
    cursor_day    INT          NOT NULL DEFAULT 1 COMMENT '当前推进到第几天（P4-2 使用）',
    create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_user_course (user_id, course_id),
    KEY idx_user_status (user_id, status)
) COMMENT 'AI 学习计划';

CREATE TABLE IF NOT EXISTS ai_learning_plan_item (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    plan_id        BIGINT       NOT NULL COMMENT '计划ID',
    day_index      INT          NOT NULL COMMENT '第几天，从1开始',
    section_id     BIGINT       NOT NULL COMMENT '课程小节ID（course_catalogue.id）',
    section_name   VARCHAR(200) DEFAULT NULL COMMENT '小节名，冗余便于展示',
    target_minutes INT          NOT NULL DEFAULT 0 COMMENT '该小节建议学习分钟数',
    status         TINYINT      NOT NULL DEFAULT 0 COMMENT '0-未完成 1-已完成',
    finish_time    DATETIME     DEFAULT NULL COMMENT '完成时间',
    create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_plan_day (plan_id, day_index)
) COMMENT 'AI 学习计划每日任务';

-- 提醒分组实验登记（P4-3 扩展）
-- 同一用户同一天只登记一次：TREATMENT 发提醒，CONTROL 不发
CREATE TABLE IF NOT EXISTS ai_remind_assignment (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id         BIGINT      NOT NULL COMMENT '用户ID',
    assign_date     DATE        NOT NULL COMMENT '实验日期',
    group_code      VARCHAR(16) NOT NULL COMMENT 'TREATMENT / CONTROL',
    plan_count      INT         NOT NULL DEFAULT 0 COMMENT '当日涉及的计划数',
    task_count      INT         NOT NULL DEFAULT 0 COMMENT '当日待完成任务数',
    completed_count INT         NOT NULL DEFAULT 0 COMMENT '当日实际完成数，日报回填',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_date (user_id, assign_date),
    KEY idx_date_group (assign_date, group_code)
) COMMENT '学习提醒分组实验登记';
