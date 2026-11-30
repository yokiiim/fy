package com.fy.ai.controller;

import com.fy.ai.context.ChatContext;
import com.fy.ai.dto.ChatDTO;
import com.fy.ai.entity.AiChatMessage;
import com.fy.ai.entity.AiChatSession;
import com.fy.ai.service.AiSessionService;
import com.fy.ai.service.ChatService;
import com.fy.ai.service.ConfirmedToolExecutor;
import com.fy.ai.vo.ChatEventVO;
import com.fy.common.exception.BizException;
import com.fy.common.result.Result;
import com.fy.config.AuthInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final ConfirmedToolExecutor confirmedToolExecutor;
    private final AiSessionService aiSessionService;

    public record ConfirmRequest(String confirmToken) {
    }

    /**
     * 流式聊天（SSE）
     * 身份由 AuthInterceptor 从 JWT 解析，显式放进 ChatContext 向下传递，未登录按游客处理
     */
    @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ChatEventVO> chat(@RequestBody ChatDTO chatDTO, HttpServletRequest request) {
        ChatContext context = ChatContext.of(request, chatDTO.getSessionId());
        return this.chatService.chat(chatDTO.getQuestion(), context);
    }

    /**
     * 停止生成（只能停止自己的会话）
     */
    @PostMapping("/stop")
    public void stop(@RequestParam("sessionId") String sessionId, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute(AuthInterceptor.ATTR_USER_ID);
        this.chatService.stop(sessionId, userId == null ? 0L : userId);
    }

    /**
     * 会话列表：只返回当前登录用户自己的会话
     */
    @GetMapping("/sessions")
    public Result<List<AiChatSession>> sessions(HttpServletRequest request) {
        ChatContext context = ChatContext.of(request, null);
        if (!context.isLogin()) {
            throw new BizException(401, "请先登录后查看会话");
        }
        return Result.success(this.aiSessionService.listSessions(context.safeUserId()));
    }

    /**
     * 会话消息回放：会话归属由服务端校验，避免越权读取他人对话
     */
    @GetMapping("/messages")
    public Result<List<AiChatMessage>> messages(@RequestParam("sessionId") String sessionId,
                                                HttpServletRequest request) {
        ChatContext context = ChatContext.of(request, null);
        if (!context.isLogin()) {
            throw new BizException(401, "请先登录后查看会话");
        }
        return Result.success(this.aiSessionService.listMessages(context.safeUserId(), sessionId));
    }

    /**
     * 确认并执行写操作：令牌一次有效，动作与参数由服务端令牌还原
     */
    @PostMapping("/confirm")
    public Result<Map<String, Object>> confirm(@RequestBody ConfirmRequest request,
                                               HttpServletRequest httpRequest) {
        ChatContext context = ChatContext.of(httpRequest, null);
        if (!context.isLogin()) {
            throw new BizException(401, "请先登录后再确认操作");
        }
        return Result.success(this.confirmedToolExecutor.confirm(request.confirmToken(), context));
    }
}
