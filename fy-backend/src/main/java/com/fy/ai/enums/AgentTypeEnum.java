package com.fy.ai.enums;

import lombok.Getter;

/**
 * 智能体类型
 */
@Getter
public enum AgentTypeEnum {
    RECOMMEND("RECOMMEND", "课程推荐智能体"),
    BUY("BUY", "课程购买智能体"),
    LEARNING("LEARNING", "学习帮手智能体"),
    EXAM("EXAM", "考试助手智能体"),
    COACH("COACH", "学习教练智能体"),
    CAREER("CAREER", "副业规划顾问智能体"),
    /** 平台规则问答：命中规则时固定话术返回，不交给模型自由生成 */
    SUPPORT("SUPPORT", "客服助手智能体");

    private final String agentName;
    private final String desc;

    AgentTypeEnum(String agentName, String desc) {
        this.agentName = agentName;
        this.desc = desc;
    }

    @Override
    public String toString() {
        return this.name();
    }

    /**
     * 通过智能体名称（ROUTE / RECOMMEND 等）查找枚举
     */
    public static AgentTypeEnum agentNameOf(String agentName) {
        if (agentName == null) {
            return null;
        }
        for (AgentTypeEnum type : values()) {
            if (type.agentName.equals(agentName) || type.name().equals(agentName)) {
                return type;
            }
        }
        return null;
    }
}
