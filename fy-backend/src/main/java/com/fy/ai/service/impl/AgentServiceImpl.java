package com.fy.ai.service.impl;

import com.fy.ai.agent.AbstractAgent;
import com.fy.ai.agent.Agent;
import com.fy.ai.config.AIProperties;
import com.fy.ai.context.ChatContext;
import com.fy.ai.context.ChatIntent;
import com.fy.ai.enums.AgentTypeEnum;
import com.fy.ai.enums.ChatEventTypeEnum;
import com.fy.ai.service.AiPersistence;
import com.fy.ai.service.AiSessionService;
import com.fy.ai.service.AiTraceService;
import com.fy.ai.service.BudgetService;
import com.fy.ai.service.ChatService;
import com.fy.ai.service.GenerateStatusService;
import com.fy.ai.service.IntentRecognizer;
import com.fy.ai.vo.ChatEventVO;
import com.fy.common.exception.BizException;
import com.fy.support.entity.ServiceTicket;
import com.fy.support.enums.PolicyScene;
import com.fy.support.service.PolicyService;
import com.fy.support.service.ServiceTicketService;
import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 智能体分发
 *
 * 顺序：明确要求人工 → 平台规则固定返回 → 意图识别 → 具体智能体。
 * 前两步不调用大模型：规则类问题必须口径统一、不可编造。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentServiceImpl implements ChatService {

    /** 用户表达「要人工」的说法，命中后直接建单，不再让模型回答 */
    private static final List<String> HUMAN_KEYWORDS =
            List.of("转人工", "人工客服", "找客服", "真人客服", "转接人工", "人工服务", "叫客服");

    private static final String RULE_MODEL = "rule-engine";

    private static final String BUDGET_MODEL = "budget-guard";

    /** 单条问题最大长度：防止超长文本直接进模型与数据库 */
    private static final int MAX_QUESTION_LENGTH = 2000;

    private final AiSessionService aiSessionService;
    private final AIProperties aiProperties;
    private final IntentRecognizer intentRecognizer;
    private final GenerateStatusService generateStatusService;
    private final AiTraceService aiTraceService;
    private final AiPersistence aiPersistence;
    private final PolicyService policyService;
    private final ServiceTicketService serviceTicketService;
    private final BudgetService budgetService;
    /** 启动时由 Spring 注入全部 Agent，按类型建索引，避免每次请求全量扫 Bean */
    private final List<Agent> agents;

    private volatile Map<AgentTypeEnum, Agent> agentIndex;

    @Override
    public Flux<ChatEventVO> chat(String question, ChatContext context) {
        // 入口校验：空问题会一路打到模型并留下空消息，必须在落库前拦住
        if (StrUtil.isBlank(question)) {
            throw new BizException(400, "问题不能为空");
        }
        question = StrUtil.trim(question);
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new BizException(400, "问题过长，请控制在 " + MAX_QUESTION_LENGTH + " 字以内");
        }
        // 用户问题先落库（会话元信息 + 消息冷存）
        this.aiSessionService.recordUserQuestion(context, question);

        // 1. 明确要求人工：直接建单，不再调用模型
        if (this.isHumanRequest(question)) {
            return this.handoff(question, context);
        }

        // 2. 会话已有未关闭工单：交给人工，AI 不抢答
        ServiceTicket active = this.serviceTicketService.activeTicket(
                context.safeUserId(), context.sessionId());
        if (active != null) {
            return this.ticketProcessing(active, context);
        }

        // 3. 平台规则：退款、发票等命中关键词后返回固定话术
        var match = this.policyService.match(question, PolicyScene.CHAT);
        if (match.isPresent()) {
            return this.ruleAnswer(match.get(), context);
        }

        // 4. 调用模型前先做预算预检：人工/规则分支不消耗模型额度，不受影响
        if (!this.budgetService.allowed(context.safeUserId())) {
            return this.budgetExceeded(context);
        }

        // 5. 其余问题交给智能体自由回答
        ChatIntent intent = this.intentRecognizer.recognize(question, context);
        AgentTypeEnum agentType = AgentTypeEnum.agentNameOf(intent.agent());
        Agent agent = this.findAgentByType(agentType);

        // 意图未实现或识别失败时回落到推荐，而不是把标签原样返回给用户
        if (agent == null) {
            agentType = AgentTypeEnum.RECOMMEND;
            agent = this.findAgentByType(agentType);
        }
        if (agent == null) {
            return Flux.just(ChatEventVO.builder()
                    .eventType(ChatEventTypeEnum.DATA.getValue())
                    .eventData("智能助手暂时不可用，请稍后再试")
                    .build(), AbstractAgent.STOP_EVENT);
        }

        this.aiSessionService.bindAgent(context, agentType.name(), aiProperties.getProvider());
        return agent.processStream(question, context);
    }

    /**
     * 超出每日 token 预算：不调用模型，返回固定话术，trace 记 BUDGET_EXCEEDED
     */
    private Flux<ChatEventVO> budgetExceeded(ChatContext context) {
        String agent = AgentTypeEnum.SUPPORT.name();
        String answer = "今日 AI 使用额度已用完，明天会自动恢复。你可以先浏览课程，或直接转人工客服。";
        this.aiSessionService.bindAgent(context, agent, BUDGET_MODEL);
        this.aiPersistence.async("budget-trace", () -> this.aiTraceService.record(context, agent, BUDGET_MODEL,
                null, null, 0L, "BUDGET_EXCEEDED", "daily budget exhausted"));
        this.aiPersistence.async("budget-message", () -> this.aiSessionService.recordAssistantAnswer(
                context, agent, BUDGET_MODEL, answer));
        log.info("[budget] 超出每日预算，跳过模型调用 userId={}", context.safeUserId());

        return Flux.just(
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.DATA.getValue())
                        .eventData(answer)
                        .build(),
                AbstractAgent.STOP_EVENT);
    }

    /**
     * 规则命中：固定话术 + 转人工入口，trace 记 RULE_HIT 便于统计规则覆盖率
     */
    private Flux<ChatEventVO> ruleAnswer(PolicyService.PolicyMatch match, ChatContext context) {
        String agent = AgentTypeEnum.SUPPORT.name();
        String answer = match.policy().getAnswer();
        this.aiSessionService.bindAgent(context, agent, RULE_MODEL);
        this.aiPersistence.async("policy-trace", () -> this.aiTraceService.record(context, agent, RULE_MODEL,
                null, null, 0L, "RULE_HIT", match.policy().getCode() + "/" + match.keyword()));
        this.aiPersistence.async("policy-message", () -> this.aiSessionService.recordAssistantAnswer(
                context, agent, RULE_MODEL, answer));
        log.info("[policy] 规则命中 code={}, keyword={}", match.policy().getCode(), match.keyword());

        return Flux.just(
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.DATA.getValue())
                        .eventData(answer)
                        .build(),
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.TRANSFER.getValue())
                        .eventData("{\"transferable\":true,\"policyCode\":\"" + match.policy().getCode() + "\"}")
                        .build(),
                AbstractAgent.STOP_EVENT);
    }

    /**
     * 转人工：建单并把工单号透给前端；同一会话 10 分钟内重复触发复用同一张单
     */
    private Flux<ChatEventVO> handoff(String question, ChatContext context) {
        if (!context.isLogin()) {
            return Flux.just(
                    ChatEventVO.builder()
                            .eventType(ChatEventTypeEnum.DATA.getValue())
                            .eventData("转人工需要先登录，登录后可在「我的工单」中提交咨询。")
                            .build(),
                    AbstractAgent.STOP_EVENT);
        }
        ServiceTicket ticket = this.serviceTicketService.create(context.safeUserId(), question,
                context.sessionId(), null, null, 1);
        String answer = "已为你转接人工客服，工单号：" + ticket.getTicketNo()
                + "。客服会尽快回复，你也可以在「我的工单」中查看进度。";
        this.aiSessionService.bindAgent(context, AgentTypeEnum.SUPPORT.name(), RULE_MODEL);
        this.aiPersistence.async("handoff-trace", () -> this.aiTraceService.record(context,
                AgentTypeEnum.SUPPORT.name(), RULE_MODEL, null, null, 0L, "HANDOFF", ticket.getTicketNo()));
        this.aiPersistence.async("handoff-message", () -> this.aiSessionService.recordAssistantAnswer(
                context, AgentTypeEnum.SUPPORT.name(), RULE_MODEL, answer));
        log.info("[handoff] 建单成功 no={}, userId={}", ticket.getTicketNo(), context.safeUserId());

        return Flux.just(
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.DATA.getValue())
                        .eventData(answer)
                        .build(),
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.TRANSFER.getValue())
                        .eventData("{\"transferable\":true,\"ticketNo\":\"" + ticket.getTicketNo() + "\"}")
                        .build(),
                AbstractAgent.STOP_EVENT);
    }

    /**
     * 工单处理中：固定提示，不再让 AI 生成，避免与客服口径冲突
     */
    private Flux<ChatEventVO> ticketProcessing(ServiceTicket ticket, ChatContext context) {
        String answer = "你的问题已转人工处理，工单号：" + ticket.getTicketNo()
                + "，客服回复后可在「我的工单」中查看。";
        this.aiPersistence.async("processing-message", () -> this.aiSessionService.recordAssistantAnswer(
                context, AgentTypeEnum.SUPPORT.name(), RULE_MODEL, answer));
        return Flux.just(
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.DATA.getValue())
                        .eventData(answer)
                        .build(),
                ChatEventVO.builder()
                        .eventType(ChatEventTypeEnum.TRANSFER.getValue())
                        .eventData("{\"transferable\":true,\"ticketNo\":\"" + ticket.getTicketNo() + "\"}")
                        .build(),
                AbstractAgent.STOP_EVENT);
    }

    private boolean isHumanRequest(String question) {
        if (StrUtil.isBlank(question)) {
            return false;
        }
        return HUMAN_KEYWORDS.stream().anyMatch(question::contains);
    }

    private Agent findAgentByType(AgentTypeEnum agentTypeEnum) {
        if (null == agentTypeEnum) {
            return null;
        }
        if (this.agentIndex == null) {
            synchronized (this) {
                if (this.agentIndex == null) {
                    Map<AgentTypeEnum, Agent> index = new HashMap<>();
                    for (Agent agent : this.agents) {
                        index.putIfAbsent(agent.getAgentType(), agent);
                    }
                    this.agentIndex = index;
                }
            }
        }
        return this.agentIndex.get(agentTypeEnum);
    }

    @Override
    public void stop(String sessionId, Long userId) {
        this.generateStatusService.stop(userId == null ? 0L : userId, sessionId);
    }

    @Override
    public String chatText(String question) {
        return "";
    }
}
