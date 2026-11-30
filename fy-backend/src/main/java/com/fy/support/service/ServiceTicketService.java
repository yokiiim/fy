package com.fy.support.service;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fy.ai.entity.AiChatMessage;
import com.fy.ai.entity.AiChatSession;
import com.fy.ai.mapper.AiChatMessageMapper;
import com.fy.ai.mapper.AiChatSessionMapper;
import com.fy.common.exception.BizException;
import com.fy.support.entity.ServiceQuickReply;
import com.fy.support.entity.ServiceTicket;
import com.fy.support.entity.ServiceTicketLog;
import com.fy.support.entity.ServiceTicketMessage;
import com.fy.support.mapper.ServiceQuickReplyMapper;
import com.fy.support.mapper.ServiceTicketLogMapper;
import com.fy.support.mapper.ServiceTicketMapper;
import com.fy.support.mapper.ServiceTicketMessageMapper;
import com.fy.support.sse.TicketEventBroker;
import com.fy.user.entity.User;
import com.fy.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 客服工单：建单、回复、认领、转派、解决、关闭
 *
 * 所有状态流转都落 service_ticket_log，便于审计与统计首响时长。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceTicketService {

    public static final int STATUS_PENDING = 1;
    public static final int STATUS_PROCESSING = 2;
    public static final int STATUS_WAIT_USER = 3;
    public static final int STATUS_RESOLVED = 4;
    public static final int STATUS_CLOSED = 5;

    public static final int SENDER_USER = 1;
    public static final int SENDER_AGENT = 2;
    public static final int SENDER_SYSTEM = 3;

    /** 涉钱、承诺、合规、数据类问题直接按高优先级建单 */
    private static final List<String> HIGH_RISK_CATEGORIES =
            List.of("REFUND", "PROMISE", "LEGAL", "SYSTEM");

    private static final String CREATE_LOCK_PREFIX = "fy:ticket:create:";

    private static final DateTimeFormatter TICKET_NO_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final ServiceTicketMapper ticketMapper;
    private final ServiceTicketMessageMapper messageMapper;
    private final ServiceTicketLogMapper logMapper;
    private final ServiceQuickReplyMapper quickReplyMapper;
    private final AiChatSessionMapper aiChatSessionMapper;
    private final AiChatMessageMapper aiChatMessageMapper;
    private final PolicyService policyService;
    private final StringRedisTemplate redisTemplate;
    private final UserMapper userMapper;
    private final TicketEventBroker eventBroker;

    // ---------------------------------------------------------------- 用户侧

    /**
     * 建单：同一个「用户 + 会话 + 分类」10 分钟内只建一张，避免连点或 AI 重复触发
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceTicket create(Long userId, String question, String sessionId,
                                Long orderId, String category, int source) {
        String cat = StrUtil.isBlank(category) ? this.policyService.categoryOf(question) : category;
        String lockKey = CREATE_LOCK_PREFIX + userId + ":"
                + (StrUtil.isBlank(sessionId) ? "direct" : sessionId) + ":" + cat;
        if (Boolean.FALSE.equals(this.redisTemplate.opsForValue()
                .setIfAbsent(lockKey, "creating", Duration.ofMinutes(10)))) {
            ServiceTicket existing = this.findExisting(lockKey);
            if (existing != null) {
                return existing;
            }
        }

        ServiceTicket ticket = new ServiceTicket();
        ticket.setTicketNo("ST" + LocalDateTime.now().format(TICKET_NO_FORMATTER)
                + RandomUtil.randomNumbers(4));
        ticket.setUserId(userId);
        ticket.setSessionId(sessionId);
        ticket.setOrderId(orderId);
        ticket.setCategory(cat);
        ticket.setTitle(StrUtil.maxLength(StrUtil.blankToDefault(question, "用户发起咨询"), 50));
        ticket.setSource(source);
        ticket.setPriority(HIGH_RISK_CATEGORIES.contains(cat) ? 3 : 2);
        ticket.setStatus(STATUS_PENDING);
        ticket.setLastMessageAt(LocalDateTime.now());
        ticket.setCreater(userId);
        this.ticketMapper.insert(ticket);

        this.appendMessage(ticket.getId(), userId, SENDER_USER, question);
        this.writeLog(ticket.getId(), userId, "CREATE", "来源=" + source + ", 分类=" + cat);
        this.redisTemplate.opsForValue().set(lockKey, String.valueOf(ticket.getId()), Duration.ofMinutes(10));
        log.info("[ticket] 新建工单 no={}, userId={}, category={}", ticket.getTicketNo(), userId, cat);
        this.publish(ticket, "CREATED");
        return ticket;
    }

    public List<ServiceTicket> myTickets(Long userId) {
        return this.ticketMapper.selectList(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getUserId, userId)
                .orderByDesc(ServiceTicket::getId)
                .last("limit 50"));
    }

    /**
     * 会话内是否存在未关闭的工单：有则 AI 不再抢答，避免「人工 + AI」两个口径
     */
    public ServiceTicket activeTicket(Long userId, String sessionId) {
        if (userId == null || userId <= 0 || StrUtil.isBlank(sessionId)) {
            return null;
        }
        return this.ticketMapper.selectOne(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getUserId, userId)
                .eq(ServiceTicket::getSessionId, sessionId)
                .in(ServiceTicket::getStatus, STATUS_PENDING, STATUS_PROCESSING, STATUS_WAIT_USER)
                .orderByDesc(ServiceTicket::getId)
                .last("limit 1"));
    }

    public TicketDetail userDetail(Long ticketId, Long userId) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        if (!userId.equals(ticket.getUserId())) {
            throw new BizException(403, "无权查看该工单");
        }
        return this.buildDetail(ticket, false);
    }

    /**
     * 用户追问：已解决/已关闭的工单不允许再发言，需重新建单
     */
    @Transactional(rollbackFor = Exception.class)
    public void userReply(Long ticketId, Long userId, String content) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        if (!userId.equals(ticket.getUserId())) {
            throw new BizException(403, "无权操作该工单");
        }
        if (ticket.getStatus() != null && ticket.getStatus() == STATUS_CLOSED) {
            throw new BizException(400, "工单已关闭，请重新发起咨询");
        }
        this.appendMessage(ticketId, userId, SENDER_USER, content);
        this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .set(ServiceTicket::getStatus, STATUS_PROCESSING)
                .set(ServiceTicket::getLastMessageAt, LocalDateTime.now()));
        this.publish(ticket, "USER_REPLY");
    }

    // ---------------------------------------------------------------- 客服侧

    public List<ServiceTicket> agentTickets(Integer status, String category, boolean mine, Long agentId) {
        var wrapper = Wrappers.<ServiceTicket>lambdaQuery();
        if (status != null) {
            wrapper.eq(ServiceTicket::getStatus, status);
        } else {
            wrapper.ne(ServiceTicket::getStatus, STATUS_CLOSED);
        }
        if (StrUtil.isNotBlank(category)) {
            wrapper.eq(ServiceTicket::getCategory, category);
        }
        if (mine) {
            wrapper.eq(ServiceTicket::getAssigneeId, agentId);
        }
        wrapper.orderByDesc(ServiceTicket::getPriority)
                .orderByAsc(ServiceTicket::getLastMessageAt)
                .last("limit 100");
        return this.ticketMapper.selectList(wrapper);
    }

    public TicketDetail agentDetail(Long ticketId) {
        return this.buildDetail(this.requireTicket(ticketId), true);
    }

    /**
     * 认领：用 update ... where assignee_id is null 防并发抢单，影响行数为 0 说明已被别人认领
     */
    @Transactional(rollbackFor = Exception.class)
    public ServiceTicket claim(Long ticketId, Long agentId) {
        this.requireTicket(ticketId);
        int rows = this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .isNull(ServiceTicket::getAssigneeId)
                .eq(ServiceTicket::getStatus, STATUS_PENDING)
                .set(ServiceTicket::getAssigneeId, agentId)
                .set(ServiceTicket::getStatus, STATUS_PROCESSING));
        if (rows == 0) {
            ServiceTicket current = this.requireTicket(ticketId);
            if (agentId.equals(current.getAssigneeId())) {
                return current;
            }
            throw new BizException(409, "工单已被其他客服认领");
        }
        this.writeLog(ticketId, agentId, "CLAIM", "认领工单");
        ServiceTicket claimed = this.requireTicket(ticketId);
        this.publish(claimed, "CLAIM");
        return claimed;
    }

    @Transactional(rollbackFor = Exception.class)
    public void agentReply(Long ticketId, Long agentId, String content) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        if (ticket.getStatus() != null && ticket.getStatus() >= STATUS_RESOLVED) {
            throw new BizException(400, "工单已结束，请让用户重新提交");
        }
        if (ticket.getAssigneeId() == null) {
            ticket = this.claim(ticketId, agentId);
        } else if (!agentId.equals(ticket.getAssigneeId())) {
            throw new BizException(403, "该工单由其他客服处理中");
        }
        this.appendMessage(ticketId, agentId, SENDER_AGENT, content);

        var update = Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .set(ServiceTicket::getStatus, STATUS_PROCESSING)
                .set(ServiceTicket::getLastMessageAt, LocalDateTime.now());
        if (ticket.getFirstReplyAt() == null) {
            update.set(ServiceTicket::getFirstReplyAt, LocalDateTime.now());
        }
        this.ticketMapper.update(null, update);
        this.writeLog(ticketId, agentId, "REPLY", StrUtil.maxLength(content, 100));
        this.publish(ticket, "AGENT_REPLY");
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long ticketId, Long agentId, Long targetAgentId, String reason) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        this.checkAssignee(ticket, agentId);
        User target = this.userMapper.selectById(targetAgentId);
        if (target == null || !Integer.valueOf(5).equals(target.getRole())
                || !Integer.valueOf(1).equals(target.getStatus())) {
            throw new BizException(400, "目标客服不存在或已停用");
        }
        this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .set(ServiceTicket::getAssigneeId, targetAgentId)
                .set(ServiceTicket::getStatus, STATUS_PROCESSING));
        this.writeLog(ticketId, agentId, "TRANSFER", "转派给 " + targetAgentId + "，原因：" + StrUtil.blankToDefault(reason, "-"));
        this.publish(ticket, "TRANSFER");
    }

    @Transactional(rollbackFor = Exception.class)
    public void resolve(Long ticketId, Long agentId, String remark) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        this.checkAssignee(ticket, agentId);
        this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .set(ServiceTicket::getStatus, STATUS_RESOLVED)
                .set(ServiceTicket::getResolvedAt, LocalDateTime.now())
                .set(ServiceTicket::getRemark, StrUtil.maxLength(StrUtil.blankToDefault(remark, "已解决"), 200)));
        this.appendMessage(ticketId, agentId, SENDER_SYSTEM, "客服已标记问题解决");
        this.writeLog(ticketId, agentId, "RESOLVE", StrUtil.blankToDefault(remark, "-"));
        this.publish(ticket, "RESOLVED");
    }

    @Transactional(rollbackFor = Exception.class)
    public void close(Long ticketId, Long agentId, boolean admin) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        if (!admin) {
            this.checkAssignee(ticket, agentId);
        }
        this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .set(ServiceTicket::getStatus, STATUS_CLOSED));
        this.appendMessage(ticketId, agentId, SENDER_SYSTEM, "工单已关闭");
        this.writeLog(ticketId, agentId, "CLOSE", admin ? "管理员关闭" : "客服关闭");
        this.publish(ticket, "CLOSED");
    }

    /**
     * 工作台角标与今日指标
     */
    public Map<String, Object> statsToday(Long agentId) {
        LocalDateTime today = LocalDate.now().atStartOfDay();
        Map<String, Object> stats = new HashMap<>();
        stats.put("pending", this.ticketMapper.selectCount(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getStatus, STATUS_PENDING)));
        stats.put("mineProcessing", this.ticketMapper.selectCount(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getAssigneeId, agentId)
                .eq(ServiceTicket::getStatus, STATUS_PROCESSING)));
        stats.put("createdToday", this.ticketMapper.selectCount(Wrappers.<ServiceTicket>lambdaQuery()
                .ge(ServiceTicket::getCreateTime, today)));
        stats.put("resolvedToday", this.ticketMapper.selectCount(Wrappers.<ServiceTicket>lambdaQuery()
                .ge(ServiceTicket::getResolvedAt, today)));

        List<ServiceTicket> replied = this.ticketMapper.selectList(Wrappers.<ServiceTicket>lambdaQuery()
                .ge(ServiceTicket::getCreateTime, today)
                .isNotNull(ServiceTicket::getFirstReplyAt));
        long avg = 0L;
        if (!replied.isEmpty()) {
            avg = Math.round(replied.stream()
                    .mapToLong(t -> ChronoUnit.SECONDS.between(t.getCreateTime(), t.getFirstReplyAt()))
                    .average().orElse(0));
        }
        stats.put("avgFirstReplySeconds", avg);
        return stats;
    }

    public List<ServiceQuickReply> quickReplies() {
        return this.quickReplyMapper.selectList(Wrappers.<ServiceQuickReply>lambdaQuery()
                .eq(ServiceQuickReply::getEnabled, 1)
                .orderByDesc(ServiceQuickReply::getUseCount)
                .last("limit 50"));
    }

    public void useQuickReply(Long id) {
        this.quickReplyMapper.update(null, Wrappers.<ServiceQuickReply>lambdaUpdate()
                .eq(ServiceQuickReply::getId, id)
                .setSql("use_count = use_count + 1"));
    }

    /**
     * 超时未认领自动升级：把优先级提到高，只升级一次（priority &lt; 3 才更新）
     */
    @Transactional(rollbackFor = Exception.class)
    public int escalateUnclaimed(int timeoutMinutes) {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<ServiceTicket> list = this.ticketMapper.selectList(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getStatus, STATUS_PENDING)
                .isNull(ServiceTicket::getAssigneeId)
                .lt(ServiceTicket::getPriority, 3)
                .lt(ServiceTicket::getCreateTime, deadline));
        int count = 0;
        for (ServiceTicket ticket : list) {
            int rows = this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                    .eq(ServiceTicket::getId, ticket.getId())
                    .lt(ServiceTicket::getPriority, 3)
                    .set(ServiceTicket::getPriority, 3));
            if (rows > 0) {
                this.writeLog(ticket.getId(), null, "ESCALATE",
                        "超过 " + timeoutMinutes + " 分钟未认领，自动升级为高优先级");
                count++;
            }
        }
        return count;
    }

    /**
     * 客服角标：待认领队列 + 分配给我且最后一条是用户发言（等我回复）
     */
    public Map<String, Object> unreadCounts(Long agentId) {
        long pending = this.ticketMapper.selectCount(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getStatus, STATUS_PENDING));
        long waitingReply = this.ticketMapper.selectCount(Wrappers.<ServiceTicket>lambdaQuery()
                .eq(ServiceTicket::getAssigneeId, agentId)
                .in(ServiceTicket::getStatus, STATUS_PENDING, STATUS_PROCESSING, STATUS_WAIT_USER)
                .eq(ServiceTicket::getLastSenderType, SENDER_USER));
        Map<String, Object> result = new HashMap<>();
        result.put("pending", pending);
        result.put("waitingReply", waitingReply);
        result.put("total", pending + waitingReply);
        return result;
    }

    /**
     * 用户评价：仅工单本人、工单已解决/已关闭、且未评价过
     */
    @Transactional(rollbackFor = Exception.class)
    public void rate(Long ticketId, Long userId, Integer score) {
        ServiceTicket ticket = this.requireTicket(ticketId);
        if (!userId.equals(ticket.getUserId())) {
            throw new BizException(403, "无权评价该工单");
        }
        if (score == null || score < 1 || score > 5) {
            throw new BizException(400, "评分需在 1-5 之间");
        }
        if (ticket.getStatus() == null
                || (ticket.getStatus() != STATUS_RESOLVED && ticket.getStatus() != STATUS_CLOSED)) {
            throw new BizException(400, "工单处理完成后才能评价");
        }
        if (ticket.getSatisfaction() != null) {
            throw new BizException(400, "该工单已评价");
        }
        this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .isNull(ServiceTicket::getSatisfaction)
                .set(ServiceTicket::getSatisfaction, score));
        this.writeLog(ticketId, userId, "RATE", score + " 星");
        this.publish(ticket, "RATED");
    }

    /**
     * 转派候选人：启用状态的客服，排除当前受理人自己
     */
    public List<AgentOption> transferTargets(Long excludeAgentId) {
        return this.userMapper.selectList(Wrappers.<User>lambdaQuery()
                        .eq(User::getRole, 5)
                        .eq(User::getStatus, 1)
                        .orderByAsc(User::getId))
                .stream()
                .filter(user -> excludeAgentId == null || !excludeAgentId.equals(user.getId()))
                .map(user -> new AgentOption(user.getId(),
                        StrUtil.blankToDefault(user.getNickname(), user.getUsername()), user.getPhone()))
                .toList();
    }

    // ---------------------------------------------------------------- 内部

    private ServiceTicket findExisting(String lockKey) {
        for (int i = 0; i < 3; i++) {
            String value = this.redisTemplate.opsForValue().get(lockKey);
            if (value != null && !"creating".equals(value)) {
                ServiceTicket ticket = this.ticketMapper.selectById(Long.valueOf(value));
                // 只复用未结束的工单；已解决/已关闭的应允许重新建单
                if (ticket != null && ticket.getStatus() != null
                        && ticket.getStatus() >= STATUS_PENDING && ticket.getStatus() <= STATUS_WAIT_USER) {
                    return ticket;
                }
                this.redisTemplate.delete(lockKey);
                return null;
            }
            try {
                Thread.sleep(80);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return null;
    }

    private ServiceTicket requireTicket(Long ticketId) {
        ServiceTicket ticket = this.ticketMapper.selectById(ticketId);
        if (ticket == null) {
            throw new BizException(404, "工单不存在");
        }
        return ticket;
    }

    private void checkAssignee(ServiceTicket ticket, Long agentId) {
        if (ticket.getAssigneeId() == null) {
            this.claim(ticket.getId(), agentId);
            return;
        }
        if (!agentId.equals(ticket.getAssigneeId())) {
            throw new BizException(403, "该工单由其他客服处理中");
        }
    }

    private void appendMessage(Long ticketId, Long senderId, int senderType, String content) {
        ServiceTicketMessage message = new ServiceTicketMessage();
        message.setTicketId(ticketId);
        message.setSenderId(senderId);
        message.setSenderType(senderType);
        message.setContent(content);
        this.messageMapper.insert(message);

        // 记录最后一条消息来自谁，未读角标据此判断「是否等我回复」
        this.ticketMapper.update(null, Wrappers.<ServiceTicket>lambdaUpdate()
                .eq(ServiceTicket::getId, ticketId)
                .set(ServiceTicket::getLastSenderType, senderType)
                .set(ServiceTicket::getLastMessageAt, LocalDateTime.now()));
    }

    private void writeLog(Long ticketId, Long operatorId, String action, String detail) {
        ServiceTicketLog log = new ServiceTicketLog();
        log.setTicketId(ticketId);
        log.setOperatorId(operatorId);
        log.setAction(action);
        log.setDetail(StrUtil.maxLength(detail, 200));
        this.logMapper.insert(log);
    }

    /**
     * 推送工单事件：客服端刷新列表/角标，用户端刷新自己的工单详情
     */
    private void publish(ServiceTicket ticket, String type) {
        this.eventBroker.publish(TicketEventBroker.TicketEvent.of(type, ticket.getId(),
                ticket.getTicketNo(), ticket.getUserId(), ticket.getAssigneeId(), ticket.getStatus()));
    }

    /**
     * 客服详情：附带工单消息、操作流水；客服可见被授权的 AI 会话上下文
     */
    private TicketDetail buildDetail(ServiceTicket ticket, boolean withAiContext) {
        List<ServiceTicketMessage> messages = this.messageMapper.selectList(
                Wrappers.<ServiceTicketMessage>lambdaQuery()
                        .eq(ServiceTicketMessage::getTicketId, ticket.getId())
                        .orderByAsc(ServiceTicketMessage::getId));
        List<ServiceTicketLog> logs = this.logMapper.selectList(
                Wrappers.<ServiceTicketLog>lambdaQuery()
                        .eq(ServiceTicketLog::getTicketId, ticket.getId())
                        .orderByAsc(ServiceTicketLog::getId));
        List<Map<String, String>> aiContext = withAiContext ? this.loadAiContext(ticket) : List.of();
        return new TicketDetail(ticket, messages, logs, aiContext);
    }

    /**
     * 只读该工单关联的会话，且必须属于同一用户；客服无法按用户 ID 查全部聊天记录
     */
    private List<Map<String, String>> loadAiContext(ServiceTicket ticket) {
        if (StrUtil.isBlank(ticket.getSessionId())) {
            return List.of();
        }
        AiChatSession session = this.aiChatSessionMapper.selectOne(Wrappers.<AiChatSession>lambdaQuery()
                .eq(AiChatSession::getUserId, ticket.getUserId())
                .eq(AiChatSession::getSessionId, ticket.getSessionId())
                .last("limit 1"));
        if (session == null) {
            return List.of();
        }
        List<AiChatMessage> list = this.aiChatMessageMapper.selectList(
                Wrappers.<AiChatMessage>lambdaQuery()
                        .eq(AiChatMessage::getChatSessionId, session.getId())
                        .orderByDesc(AiChatMessage::getId)
                        .last("limit 6"));
        Collections.reverse(list);
        List<Map<String, String>> result = new ArrayList<>();
        for (AiChatMessage message : list) {
            Map<String, String> item = new HashMap<>();
            item.put("role", message.getRole());
            item.put("content", StrUtil.maxLength(message.getContent(), 300));
            result.add(item);
        }
        return result;
    }

    public record TicketDetail(ServiceTicket ticket,
                               List<ServiceTicketMessage> messages,
                               List<ServiceTicketLog> logs,
                               List<Map<String, String>> aiContext) {
    }

    public record AgentOption(Long id, String nickname, String phone) {
    }
}
