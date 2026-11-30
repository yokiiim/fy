package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 调用链路（对应 ai_trace）
 * 每次模型调用一行，用于定位「检索错 / 工具错 / 模型错」以及成本核算
 */
@Data
@TableName("ai_trace")
public class AiTrace {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String requestId;

    private String sessionId;

    private Long userId;

    /** 本次调用的智能体类型 */
    private String agentType;

    /** 响应元数据中的模型名 */
    private String model;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer latencyMs;

    /** 本次请求触发的工具调用次数 */
    private Integer toolCalls;

    /** SUCCESS / FAILED / STOPPED */
    private String status;

    private String errorMsg;

    private LocalDateTime createTime;
}
