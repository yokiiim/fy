package com.fy.support.enums;

/**
 * 规则生效场景
 *
 * ALL 表示两类入口都参与匹配；CHAT 只在 AI 对话固定回答；TICKET 只在建单时用于归类。
 */
public enum PolicyScene {
    CHAT,
    TICKET
}
