package com.fy.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 工具调用记录（对应 ai_tool_call）
 *
 * 三个用途：
 * 1. 幂等：idem_key 唯一索引，重复的写操作直接返回首次结果
 * 2. 审计：谁在什么会话里调了什么工具、入参哈希、耗时
 * 3. 恢复：PENDING 状态是服务重启后的扫尾依据
 */
@Data
@TableName("ai_tool_call")
public class AiToolCall {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String requestId;

    private String sessionId;

    private Long userId;

    private String toolName;

    /** 入参 SHA-256 */
    private String argsHash;

    /** 幂等键：SESSION 作用域为 userId + sessionId + toolName + argsHash；BUSINESS 作用域不含 sessionId，带时间窗口 */
    private String idemKey;

    /** PENDING / SUCCESS / FAILED */
    private String status;

    private String resultJson;

    private Integer costMs;

    private String errorMsg;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
