package com.fy.support.sse;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 工单事件推送：客服订阅全量事件，用户只订阅自己的工单
 *
 * 单机 demo 不引入 MQ / WebSocket，直接用 SseEmitter 长连接；
 * 30 分钟超时后由前端自动重连，25 秒发一次注释心跳防止代理断流。
 */
@Slf4j
@Component
public class TicketEventBroker {

    private static final long TIMEOUT_MS = 30 * 60 * 1000L;

    private final List<SseEmitter> agentEmitters = new CopyOnWriteArrayList<>();
    private final Map<Long, List<SseEmitter>> userEmitters = new ConcurrentHashMap<>();

    public SseEmitter subscribeAgent() {
        return this.register(this.agentEmitters);
    }

    public SseEmitter subscribeUser(Long userId) {
        return this.register(this.userEmitters.computeIfAbsent(userId, key -> new CopyOnWriteArrayList<>()));
    }

    /**
     * 广播：客服侧全量 + 该工单归属用户
     */
    public void publish(TicketEvent event) {
        for (SseEmitter emitter : this.agentEmitters) {
            this.send(emitter, event, this.agentEmitters);
        }
        List<SseEmitter> emitters = this.userEmitters.get(event.userId());
        if (emitters != null) {
            for (SseEmitter emitter : emitters) {
                this.send(emitter, event, emitters);
            }
        }
    }

    @Scheduled(fixedDelay = 25_000, initialDelay = 25_000)
    public void heartbeat() {
        for (SseEmitter emitter : this.agentEmitters) {
            this.ping(emitter, this.agentEmitters);
        }
        for (List<SseEmitter> emitters : this.userEmitters.values()) {
            for (SseEmitter emitter : emitters) {
                this.ping(emitter, emitters);
            }
        }
    }

    private SseEmitter register(List<SseEmitter> emitters) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(e -> emitters.remove(emitter));
        this.send(emitter, TicketEvent.of("CONNECTED", null, null, null, null, null), emitters);
        return emitter;
    }

    private void ping(SseEmitter emitter, List<SseEmitter> emitters) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().comment("ping"));
            }
        } catch (Exception e) {
            emitters.remove(emitter);
            this.completeQuietly(emitter, e);
        }
    }

    private void send(SseEmitter emitter, TicketEvent event, List<SseEmitter> emitters) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().name("ticket").data(event));
            }
        } catch (Exception e) {
            emitters.remove(emitter);
            this.completeQuietly(emitter, e);
            log.debug("[ticket-sse] 推送失败，已移除连接：{}", e.getMessage());
        }
    }

    /**
     * 关闭异常连接：连接已断开时 completeWithError 仍可能抛 IllegalStateException
     * （Tomcat 已进入错误态），必须吞掉，否则异常会穿透到业务事务导致建单/回复回滚 500
     */
    private void completeQuietly(SseEmitter emitter, Exception cause) {
        try {
            emitter.completeWithError(cause);
        } catch (Exception ignore) {
            log.debug("[ticket-sse] 连接已失效，忽略关闭异常：{}", ignore.getMessage());
        }
    }

    public record TicketEvent(String type,
                              Long ticketId,
                              String ticketNo,
                              Long userId,
                              Long assigneeId,
                              Integer status,
                              LocalDateTime time) {

        public static TicketEvent of(String type, Long ticketId, String ticketNo,
                                     Long userId, Long assigneeId, Integer status) {
            return new TicketEvent(type, ticketId, ticketNo, userId, assigneeId, status, LocalDateTime.now());
        }
    }
}
