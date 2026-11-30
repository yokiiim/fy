package com.fy.ai.enums;

import lombok.Getter;

/**
 * 聊天消息事件类型
 */
@Getter
public enum ChatEventTypeEnum {
    DATA(1001, "数据事件"),
    STOP(1002, "停止事件"),
    PARAM(1003, "参数事件"),
    /** 转人工事件：data 携带 ticketNo / policyCode，前端据此展示「转人工」入口 */
    TRANSFER(1004, "转人工事件"),
    /** 写操作确认事件：data 携带 confirmToken / confirmText，前端渲染确认卡片 */
    CONFIRM(1005, "确认事件");

    private final int value;
    private final String desc;

    ChatEventTypeEnum(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
