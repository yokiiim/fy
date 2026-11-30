package com.fy.ai.enums;

/**
 * 幂等作用域
 *
 * SESSION：userId + sessionId + 工具 + 入参，同一会话内去重（默认，适用于收藏、加购等状态型操作）
 * BUSINESS：userId + 工具 + 入参 + 时间窗口，跨会话去重（适用于下单这类一次性交易）
 */
public enum IdemScope {

    SESSION,

    BUSINESS
}
