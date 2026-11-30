package com.fy.support.controller;

import cn.hutool.core.util.StrUtil;
import com.fy.common.context.UserContext;
import com.fy.common.exception.BizException;
import com.fy.common.result.Result;
import com.fy.support.entity.PlatformPolicy;
import com.fy.support.entity.ServiceQuickReply;
import com.fy.support.entity.ServiceTicket;
import com.fy.support.service.PolicyService;
import com.fy.support.service.ServiceTicketService;
import com.fy.support.sse.TicketEventBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * 客服工作台接口
 *
 * /api/service/** 由 AdminInterceptor 限制为客服(5)与超管(0)
 */
@RestController
@RequestMapping("/api/service")
@RequiredArgsConstructor
public class ServiceWorkbenchController {

    private final ServiceTicketService ticketService;
    private final PolicyService policyService;
    private final TicketEventBroker eventBroker;

    public record ReplyRequest(String content, Long quickReplyId) {
    }

    public record TransferRequest(Long targetAgentId, String reason) {
    }

    public record ResolveRequest(String remark) {
    }

    @GetMapping("/tickets")
    public Result<List<ServiceTicket>> tickets(@RequestParam(required = false) Integer status,
                                               @RequestParam(required = false) String category,
                                               @RequestParam(defaultValue = "false") boolean mine) {
        return Result.success(this.ticketService.agentTickets(status, category, mine,
                UserContext.requireUserId()));
    }

    @GetMapping("/tickets/{id}")
    public Result<ServiceTicketService.TicketDetail> detail(@PathVariable Long id) {
        return Result.success(this.ticketService.agentDetail(id));
    }

    /**
     * 工单实时推送：客服订阅全量事件，页面收到后刷新列表、角标与当前详情
     */
    @GetMapping("/tickets/stream")
    public SseEmitter stream() {
        UserContext.requireUserId();
        return this.eventBroker.subscribeAgent();
    }

    /**
     * 转派候选人：启用状态的客服，前端用于下拉选择
     */
    @GetMapping("/agents")
    public Result<List<ServiceTicketService.AgentOption>> agents() {
        return Result.success(this.ticketService.transferTargets(UserContext.requireUserId()));
    }

    @PostMapping("/tickets/{id}/claim")
    public Result<ServiceTicket> claim(@PathVariable Long id) {
        return Result.success(this.ticketService.claim(id, UserContext.requireUserId()));
    }

    @PostMapping("/tickets/{id}/reply")
    public Result<Void> reply(@PathVariable Long id, @RequestBody ReplyRequest request) {
        if (StrUtil.isBlank(request.content())) {
            throw new BizException(400, "回复内容不能为空");
        }
        if (request.quickReplyId() != null) {
            this.ticketService.useQuickReply(request.quickReplyId());
        }
        this.ticketService.agentReply(id, UserContext.requireUserId(), request.content());
        return Result.success();
    }

    @PostMapping("/tickets/{id}/transfer")
    public Result<Void> transfer(@PathVariable Long id, @RequestBody TransferRequest request) {
        if (request.targetAgentId() == null) {
            throw new BizException(400, "请选择要转派的客服");
        }
        this.ticketService.transfer(id, UserContext.requireUserId(),
                request.targetAgentId(), request.reason());
        return Result.success();
    }

    @PostMapping("/tickets/{id}/resolve")
    public Result<Void> resolve(@PathVariable Long id, @RequestBody(required = false) ResolveRequest request) {
        this.ticketService.resolve(id, UserContext.requireUserId(),
                request == null ? null : request.remark());
        return Result.success();
    }

    @PostMapping("/tickets/{id}/close")
    public Result<Void> close(@PathVariable Long id) {
        boolean admin = Integer.valueOf(0).equals(UserContext.getRole());
        this.ticketService.close(id, UserContext.requireUserId(), admin);
        return Result.success();
    }

    @GetMapping("/stats/today")
    public Result<Map<String, Object>> stats() {
        return Result.success(this.ticketService.statsToday(UserContext.requireUserId()));
    }

    /**
     * 角标：待认领 + 分配给我且等回复的数量
     */
    @GetMapping("/unread")
    public Result<Map<String, Object>> unread() {
        return Result.success(this.ticketService.unreadCounts(UserContext.requireUserId()));
    }

    @GetMapping("/policies")
    public Result<List<PlatformPolicy>> policies(@RequestParam(required = false) String keyword) {
        return Result.success(this.policyService.list(keyword));
    }

    @GetMapping("/quick-replies")
    public Result<List<ServiceQuickReply>> quickReplies() {
        return Result.success(this.ticketService.quickReplies());
    }

    @PostMapping("/quick-replies/{id}/use")
    public Result<Void> useQuickReply(@PathVariable Long id) {
        this.ticketService.useQuickReply(id);
        return Result.success();
    }
}
