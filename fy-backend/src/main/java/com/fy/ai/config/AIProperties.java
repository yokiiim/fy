package com.fy.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 相关配置属性
 * 说明：模型 api-key / base-url / model 走 Spring AI 官方前缀
 * spring.ai.dashscope.* / spring.ai.openai.*，此处只保留切换开关和记忆配置。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "fy.ai")
public class AIProperties {

    /**
     * 使用的模型提供方：dashscope / dashscope-compatible / openai
     * dashscope：官方原生 text-generation 接口，只支持老模型
     * dashscope-compatible：百炼的 OpenAI 兼容接口，qwen4-max / qwen3.7-plus 等新模型只能走这里
     */
    private String provider = "dashscope";

    /**
     * 百炼 OpenAI 兼容模式地址
     */
    private String compatibleBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode";

    private Memory memory = new Memory();

    private Tool tool = new Tool();

    private Rag rag = new Rag();

    private Plan plan = new Plan();

    private Budget budget = new Budget();

    /**
     * 对话模型候选链：按顺序尝试，前几个是免费额度模型，最后放付费模型兜底
     */
    private List<String> chatModels = new ArrayList<>();

    @Data
    public static class Rag {
        /**
         * 检索返回的最大片段数
         */
        private int topK = 4;
        /**
         * 相似度阈值，低于该值视为「知识库无命中」，直接拒答
         */
        private double similarityThreshold = 0.4;
        /**
         * 向量索引持久化文件（SimpleVectorStore 的 JSON 快照）
         */
        private String indexFile = "./data/rag-index.json";
        /**
         * 启动时是否重建索引（数据量小，重建成本低）
         */
        private boolean rebuildOnStartup = true;
    }

    @Data
    public static class Budget {
        /**
         * 是否开启用量治理；Redis 不可用时放行，避免治理组件拖垮主链路
         */
        private boolean enabled = true;
        /**
         * 单用户每日 token 预算（prompt + completion），<=0 表示不限制；游客不参与
         */
        private int dailyTokensPerUser = 100000;
        /**
         * 单次回答最大 completion tokens，<=0 表示不限制
         */
        private int maxCompletionTokens = 1500;
    }

    @Data
    public static class Plan {
        private RemindExperiment remindExperiment = new RemindExperiment();

        /**
         * 学习提醒分组实验：按用户稳定分桶，对照组不发提醒，用于评估提醒的增量效果
         */
        @Data
        public static class RemindExperiment {
            /**
             * 是否开启；关闭时所有用户都发送（等同于全量实验组）
             */
            private boolean enabled = false;
            /**
             * 发送组比例（0~100），其余为对照组
             */
            private int treatmentPercent = 50;
        }
    }

    @Data
    public static class Memory {
        /**
         * 窗口最大消息数
         */
        private int max = 100;
        /**
         * 记忆存储方式：Redis（预留 MYSQL / MongoDB）
         */
        private String type = "Redis";
    }

    @Data
    public static class Tool {
        /**
         * 单个工具执行超时（毫秒）
         */
        private long timeoutMs = 10000;

        /**
         * 工具结果回传给模型的最大字符数，防止上下文膨胀
         */
        private int maxResultChars = 4000;

        /**
         * 业务级幂等的去重窗口（秒）
         * 跨会话重复提交只在这个窗口内被拦截；窗口外视为用户的新一次业务意图，
         * 避免订单取消后永远无法重新购买。
         */
        private long businessIdemWindowSeconds = 600;
    }
}
