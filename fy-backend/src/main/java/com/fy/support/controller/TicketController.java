package com.fy.support.controller;

import cn.hutool.core.util.StrUtil;
import com.fy.common.context.UserContext;
import com.fy.common.exception.BizException;
import com.fy.common.result.Result;
import com.fy.support.entity.ServiceTicket;
import com.fy.support.service.ServiceTicketService;
import com.fy.support.sse.TicketEventBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * 用户工单入口：主动发起转人工、查看进度、补充说明
 */
@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final ServiceTicketService ticketService;
    private final TicketEventBroker eventBroker;

    public record CreateRequest(String question, String sessionId, Long orderId, String category) {
    }

    public record MessageRequest(String content) {
    }

    public record RateRequest(Integer score) {
    }

    @PostMapping
    public Result<ServiceTicket> create(@RequestBody CreateRequest request) {
        Long userId = UserContext.requireUserId();
        if (StrUtil.isBlank(request.question())) {
            throw new BizException(400, "请描述遇到的问题");
        }
        return Result.success(this.ticketService.create(userId, request.question(),
                request.sessionId(), request.orderId(), request.category(), 2));
    }

    @GetMapping("/my")
    public Result<List<ServiceTicket>> my() {
        return Result.success(this.ticketService.myTickets(UserContext.requireUserId()));
    }

    /**
     * 我的工单实时推送：只推本人工单，客服回复/状态变更后页面自动刷新
     */
    @GetMapping("/stream")
    public SseEmitter stream() {
        return this.eventBroker.subscribeUser(UserContext.requireUserId());
    }

    @GetMapping("/{id}")
    public Result<ServiceTicketService.TicketDetail> detail(@PathVariable Long id) {
        return Result.success(this.ticketService.userDetail(id, UserContext.requireUserId()));
    }

    @PostMapping("/{id}/messages")
    public Result<Void> reply(@PathVariable Long id, @RequestBody MessageRequest request) {
        if (StrUtil.isBlank(request.content())) {
            throw new BizException(400, "回复内容不能为空");
        }
        this.ticketService.userReply(id, UserContext.requireUserId(), request.content());
        return Result.success();
    }

    /**
     * 满意度评价：工单解决/关闭后，本人可评一次
     */
    @PostMapping("/{id}/rate")
    public Result<Void> rate(@PathVariable Long id, @RequestBody RateRequest request) {
        this.ticketService.rate(id, UserContext.requireUserId(), request.score());
        return Result.success();
    }
}
