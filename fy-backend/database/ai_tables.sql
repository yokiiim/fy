-- AI 落库表（P1）
-- 会话、消息、调用链路、工具调用记录；可重复执行

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS ai_chat_session (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id    VARCHAR(64)  NOT NULL COMMENT '客户端会话 ID',
    user_id       BIGINT       NOT NULL DEFAULT 0 COMMENT '用户 ID，0=游客',
    title         VARCHAR(100) DEFAULT NULL COMMENT '会话标题（首问截断）',
    agent_type    VARCHAR(30)  DEFAULT NULL COMMENT '最近命中的智能体',
    model         VARCHAR(64)  DEFAULT NULL COMMENT '最近使用的模型',
    message_count INT          NOT NULL DEFAULT 0 COMMENT '消息条数',
    last_time     DATETIME     DEFAULT NULL COMMENT '最后消息时间',
    create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_session (user_id, session_id),
    KEY idx_user (user_id)
) COMMENT 'AI 会话元信息';

CREATE TABLE IF NOT EXISTS ai_chat_message (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    chat_session_id BIGINT      NOT NULL COMMENT '关联 ai_chat_session.id',
    user_id         BIGINT      NOT NULL DEFAULT 0 COMMENT '用户 ID',
    role            VARCHAR(16) NOT NULL COMMENT 'user / assistant',
    content         MEDIUMTEXT COMMENT '消息内容',
    request_id      VARCHAR(64) DEFAULT NULL COMMENT '同一次请求的 user/assistant 关联',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    KEY idx_session (chat_session_id),
    KEY idx_request (request_id)
) COMMENT 'AI 对话消息冷存';

CREATE TABLE IF NOT EXISTS ai_trace (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT,
    request_id        VARCHAR(64) NOT NULL COMMENT '请求 ID',
    session_id        VARCHAR(64) NOT NULL COMMENT '会话 ID',
    user_id           BIGINT      DEFAULT NULL COMMENT '用户 ID',
    agent_type        VARCHAR(30) DEFAULT NULL COMMENT '智能体类型，ROUTER 表示意图识别',
    model             VARCHAR(64) DEFAULT NULL COMMENT '实际模型名',
    prompt_tokens     INT         DEFAULT NULL,
    completion_tokens INT         DEFAULT NULL,
    latency_ms        INT         DEFAULT NULL,
    tool_calls        INT         NOT NULL DEFAULT 0,
    status            VARCHAR(16) NOT NULL COMMENT 'SUCCESS / FAILED / STOPPED / UNGROUNDED / REFUSED',
    error_msg         VARCHAR(500) DEFAULT NULL,
    create_time       DATETIME    DEFAULT CURRENT_TIMESTAMP,
    KEY idx_session (session_id),
    KEY idx_request (request_id)
) COMMENT 'AI 调用链路';

CREATE TABLE IF NOT EXISTS ai_tool_call (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    request_id  VARCHAR(64)  NOT NULL COMMENT '请求 ID',
    session_id  VARCHAR(64)  DEFAULT NULL COMMENT '会话 ID',
    user_id     BIGINT       DEFAULT NULL COMMENT '用户 ID',
    tool_name   VARCHAR(64)  NOT NULL COMMENT '工具名',
    args_hash   VARCHAR(64)  NOT NULL COMMENT '入参 SHA-256',
    idem_key    VARCHAR(128) NOT NULL COMMENT '幂等键',
    status      VARCHAR(16)  NOT NULL COMMENT 'PENDING / SUCCESS / FAILED',
    result_json MEDIUMTEXT COMMENT '首次执行结果，用于幂等重放',
    cost_ms     INT          DEFAULT NULL,
    error_msg   VARCHAR(500) DEFAULT NULL,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_idem (idem_key),
    KEY idx_request (request_id),
    KEY idx_session (session_id)
) COMMENT 'AI 工具调用记录';
