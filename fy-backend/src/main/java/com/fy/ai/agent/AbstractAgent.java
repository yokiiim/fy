package com.fy.ai.agent;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.fy.ai.config.AIProperties;
import com.fy.ai.config.ModelCandidates;
import com.fy.ai.config.ToolResultHolder;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.enums.ChatEventTypeEnum;
import com.fy.ai.service.AiPersistence;
import com.fy.ai.service.AiSessionService;
import com.fy.ai.service.AiTraceService;
import com.fy.ai.service.BudgetService;
import com.fy.ai.service.GenerateStatusService;
import com.fy.ai.vo.ChatEventVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.SignalType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public abstract class AbstractAgent implements Agent {

    public static final ChatEventVO STOP_EVENT = ChatEventVO.builder().eventType(ChatEventTypeEnum.STOP.getValue()).build();

    @Resource
    private ChatClient chatClient;
    @Resource
    private ChatMemory chatMemory;
    @Resource
    private AiTraceService aiTraceService;
    @Resource
    private AiSessionService aiSessionService;
    @Resource
    private GenerateStatusService generateStatusService;
    @Resource
    private AiPersistence aiPersistence;
    @Resource
    private AIProperties aiProperties;
    @Resource
    private ModelCandidates modelCandidates;
    @Resource
    private BudgetService budgetService;

    @Override
    public Flux<ChatEventVO> processStream(String question, ChatContext context) {
        return this.processStream(question, Map.of(), context);
    }

    /**
     * 供子类注入动态提示词参数的流式入口（如 RAG 的参考资料块）
     */
    protected Flux<ChatEventVO> processStream(String question,
                                              Map<String, Object> systemParams,
                                              ChatContext context) {
        var ctx = this.fixedContext(context);
        var outputBuilder = new StringBuilder();
        var usageRef = new AtomicReference<Usage>();
        var modelRef = new AtomicReference<String>();
        var errorRef = new AtomicReference<String>();
        // 服务端「停止生成」通过 takeWhile 正常结束流，需要用标记区分，否则会被记成 SUCCESS
        var stoppedRef = new AtomicBoolean(false);
        var start = System.currentTimeMillis();

        return this.streamWithFallback(question, systemParams, ctx)
                .doFirst(() -> generateStatusService.start(ctx.safeUserId(), ctx.sessionId()))
                .doOnError(throwable -> {
                    errorRef.set(throwable.getMessage());
                    generateStatusService.stop(ctx.safeUserId(), ctx.sessionId());
                })
                .doOnComplete(() -> generateStatusService.stop(ctx.safeUserId(), ctx.sessionId()))
                .doOnCancel(() -> {
                    generateStatusService.stop(ctx.safeUserId(), ctx.sessionId());
                    aiPersistence.async("stop-history",
                            () -> this.saveStopHistoryRecord(ctx.conversationId(), outputBuilder.toString()));
                })
                .takeWhile(response -> {
                    boolean active = generateStatusService.isActive(ctx.safeUserId(), ctx.sessionId());
                    if (!active) {
                        stoppedRef.set(true);
                    }
                    return active;
                })
                .map(chatResponse -> {
                    var text = this.extractText(chatResponse);
                    outputBuilder.append(text);
                    this.captureMetadata(chatResponse, usageRef, modelRef);

                    if (StrUtil.equals(this.finishReason(chatResponse), Constant.STOP)) {
                        var messageId = chatResponse.getMetadata().getId();
                        ToolResultHolder.put(messageId, Constant.REQUEST_ID, ctx.requestId());
                    }

                    return ChatEventVO.builder()
                            .eventData(text)
                            .eventType(ChatEventTypeEnum.DATA.getValue())
                            .build();
                })
                // 推理/工具增量会产生大量空文本，过滤掉，减少 SSE 带宽与前端无意义刷新
                .filter(event -> event.getEventData() instanceof String text && !text.isBlank())
                .concatWith(Flux.defer(() -> {
                    var result = ToolResultHolder.get(ctx.requestId());
                    if (ObjectUtil.isEmpty(result)) {
                        return Flux.just(STOP_EVENT);
                    }
                    ToolResultHolder.remove(ctx.requestId());
                    var events = new ArrayList<ChatEventVO>();
                    // 写操作确认请求单独成事件，前端据此渲染确认卡片
                    Object confirm = result.remove(Constant.CONFIRM_REQUEST);
                    if (confirm != null) {
                        events.add(ChatEventVO.builder()
                                .eventType(ChatEventTypeEnum.CONFIRM.getValue())
                                .eventData(confirm)
                                .build());
                    }
                    if (!result.isEmpty()) {
                        events.add(ChatEventVO.builder()
                                .eventType(ChatEventTypeEnum.PARAM.getValue())
                                .eventData(result)
                                .build());
                    }
                    events.add(STOP_EVENT);
                    return Flux.fromIterable(events);
                }))
                .doFinally(signalType -> {
                    // 落库统一走异步调度器，避免在 Reactor 线程上执行阻塞 JDBC
                    var content = outputBuilder.toString();
                    var status = stoppedRef.get()
                            ? "STOPPED"
                            : this.finalStatus(this.statusOf(signalType), content, ctx);
                    var error = errorRef.get();
                    // 子类可能在 finalStatus 里读取请求级标记（如 RAG 的 UNGROUNDED），必须在状态计算后再回收
                    ToolResultHolder.remove(ctx.requestId());
                    aiPersistence.async("trace",
                            () -> this.recordTrace(ctx, start, usageRef, modelRef, status, error));
                    aiPersistence.async("assistant-message",
                            () -> aiSessionService.recordAssistantAnswer(ctx, this.getAgentType().name(),
                                    this.modelOf(modelRef), content));
                    // 按实际 usage 记账：流结束（正常/停止/异常）都要计入，避免预算被绕过
                    var usage = usageRef.get();
                    if (usage != null) {
                        aiPersistence.async("budget-consume", () -> budgetService.consume(
                                ctx.safeUserId(), usage.getPromptTokens(), usage.getCompletionTokens()));
                    }
                });
    }

    @Override
    public String process(String question, ChatContext context) {
        var ctx = this.fixedContext(context);
        var usageRef = new AtomicReference<Usage>();
        var modelRef = new AtomicReference<String>();
        var start = System.currentTimeMillis();
        try {
            ChatResponse response = this.getChatClientRequest(question, Map.of(), ctx, null)
                    .call()
                    .chatResponse();
            this.captureMetadata(response, usageRef, modelRef);
            this.recordTrace(ctx, start, usageRef, modelRef, "SUCCESS", null);
            return this.extractText(response);
        } catch (RuntimeException e) {
            this.recordTrace(ctx, start, usageRef, modelRef, "FAILED", e.getMessage());
            throw e;
        }
    }

    /**
     * 模型兜底：按候选链依次尝试，只有「还没吐出任何内容」时才允许切换，
     * 避免已经给用户输出一半又从头再来
     */
    private Flux<ChatResponse> streamWithFallback(String question,
                                                  Map<String, Object> systemParams,
                                                  ChatContext context) {
        List<String> models = this.modelCandidates.chatModels();
        List<String> attempts = models.isEmpty() ? List.of("") : models;
        var emitted = new AtomicBoolean(false);
        return this.attempt(attempts, 0, question, systemParams, context, emitted);
    }

    private Flux<ChatResponse> attempt(List<String> models,
                                       int index,
                                       String question,
                                       Map<String, Object> systemParams,
                                       ChatContext context,
                                       AtomicBoolean emitted) {
        String model = models.get(index);
        return this.getChatClientRequest(question, systemParams, context, model)
                .stream()
                .chatResponse()
                .doOnNext(response -> {
                    if (StrUtil.isNotBlank(this.extractText(response))) {
                        emitted.set(true);
                    }
                })
                .onErrorResume(e -> {
                    if (index + 1 < models.size() && !emitted.get()) {
                        String next = models.get(index + 1);
                        log.warn("[model] {} 调用失败，切换 {}: {}", StrUtil.blankToDefault(model, "默认"), next, e.getMessage());
                        return this.attempt(models, index + 1, question, systemParams, context, emitted);
                    }
                    return Flux.error(e);
                });
    }

    private ChatClient.ChatClientRequestSpec getChatClientRequest(String question,
                                                                  Map<String, Object> systemParams,
                                                                  ChatContext context,
                                                                  String model) {
        ChatClient.ChatClientRequestSpec spec = this.chatClient.prompt()
                .system(promptSystemSpec -> promptSystemSpec.text(this.systemMessage())
                        .params(systemParams))
                .advisors(advisorSpec -> advisorSpec.advisors(this.advisors()).params(this.advisorParams(context)))
                // 注意：已构造好的 ToolCallback 必须用 toolCallbacks 传入，
                // tools(Object...) 只会扫描对象上的 @Tool 方法
                .toolCallbacks(this.toolCallbacks())
                .toolContext(this.buildToolContext(context));
        if (StrUtil.isNotBlank(model)) {
            spec = spec.options(this.modelCandidates.optionsOf(model));
        }
        return spec.user(question);
    }

    /**
     * 工具上下文：身份信息由框架显式传入，工具执行线程不再依赖 ThreadLocal
     */
    private Map<String, Object> buildToolContext(ChatContext context) {
        Map<String, Object> toolContext = new HashMap<>();
        toolContext.put(Constant.USER_ID, context.safeUserId());
        toolContext.put(Constant.ROLE, context.role());
        toolContext.put(Constant.SESSION_ID, context.sessionId());
        toolContext.put(Constant.REQUEST_ID, context.requestId());
        toolContext.putAll(this.toolContext(context));
        return toolContext;
    }

    private ChatContext fixedContext(ChatContext context) {
        if (StrUtil.isNotBlank(context.requestId())) {
            return context;
        }
        return context.withRequestId(IdUtil.fastSimpleUUID());
    }

    private String extractText(ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null || chatResponse.getResult().getOutput() == null) {
            return "";
        }
        return StrUtil.nullToEmpty(chatResponse.getResult().getOutput().getText());
    }

    private String finishReason(ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null
                || chatResponse.getResult().getMetadata() == null) {
            return null;
        }
        return chatResponse.getResult().getMetadata().getFinishReason();
    }

    private void captureMetadata(ChatResponse chatResponse,
                                 AtomicReference<Usage> usageRef,
                                 AtomicReference<String> modelRef) {
        if (chatResponse == null || chatResponse.getMetadata() == null) {
            return;
        }
        if (chatResponse.getMetadata().getUsage() != null) {
            usageRef.set(chatResponse.getMetadata().getUsage());
        }
        if (StrUtil.isNotBlank(chatResponse.getMetadata().getModel())) {
            modelRef.set(chatResponse.getMetadata().getModel());
        }
    }

    private String statusOf(SignalType signalType) {
        if (signalType == SignalType.ON_ERROR) {
            return "FAILED";
        }
        if (signalType == SignalType.CANCEL) {
            return "STOPPED";
        }
        return "SUCCESS";
    }

    /**
     * 子类可基于最终回答修正落库状态，例如 RAG 回答未落地时标记 UNGROUNDED
     */
    protected String finalStatus(String status, String answer, ChatContext context) {
        return status;
    }

    private void recordTrace(ChatContext context,
                             long start,
                             AtomicReference<Usage> usageRef,
                             AtomicReference<String> modelRef,
                             String status,
                             String errorMsg) {
        Usage usage = usageRef.get();
        try {
            this.aiTraceService.record(context,
                    this.getAgentType().name(),
                    this.modelOf(modelRef),
                    usage == null ? null : usage.getPromptTokens(),
                    usage == null ? null : usage.getCompletionTokens(),
                    System.currentTimeMillis() - start,
                    status,
                    errorMsg);
        } catch (Exception e) {
            log.warn("[ai-trace] 记录失败, requestId={}, error={}", context.requestId(), e.getMessage());
        }
    }

    private String modelOf(AtomicReference<String> modelRef) {
        return StrUtil.isBlank(modelRef.get()) ? aiProperties.getProvider() : modelRef.get();
    }

    private void saveStopHistoryRecord(String conversationId, String content) {
        if (StrUtil.isBlank(content)) {
            return;
        }
        this.chatMemory.add(conversationId, new AssistantMessage(content));
    }

    @Override
    public void stop(ChatContext context) {
        generateStatusService.stop(context.safeUserId(), context.sessionId());
    }

    @Override
    public Map<String, Object> advisorParams(ChatContext context) {
        return Map.of(ChatMemory.CONVERSATION_ID, context.conversationId());
    }
}
