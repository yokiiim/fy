package com.fy.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台规则库（platform_policy）
 *
 * 命中关键词的问题由规则直接返回固定话术，不经过大模型，保证口径统一、不可编造。
 */
@Data
@TableName("platform_policy")
public class PlatformPolicy {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 规则编号，如 REFUND_01 */
    private String code;

    private String category;

    /** 生效范围：ALL-全部 CHAT-AI对话 TICKET-工单归类 */
    private String scope;

    private String title;

    /** 逗号分隔，任意命中即匹配 */
    private String keywords;

    /** 逗号分隔，命中则跳过该规则 */
    private String excludeKeywords;

    private String answer;

    private Integer version;

    private Integer priority;

    /** 命中次数，AI 对话与工单归类都累计 */
    private Integer hitCount;

    /** 最后命中时间 */
    private LocalDateTime lastHitAt;

    private Integer status;

    private LocalDateTime effectiveTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
