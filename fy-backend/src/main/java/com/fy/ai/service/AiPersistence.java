package com.fy.ai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

/**
 * AI 落库异步执行器
 *
 * 背景：SSE 的 doFinally 跑在 Reactor/Netty 线程上，直接做阻塞 JDBC 会拖住事件循环，
 * 表现为其他用户的流式响应卡顿。
 *
 * 方案：独立的 boundedElastic 调度器，和 Web 请求隔离；异常必须在这里兜底，
 * 因为异步任务没有调用方接收异常。
 */
@Slf4j
@Component
public class AiPersistence {

    private static final Scheduler SCHEDULER =
            Schedulers.newBoundedElastic(8, 10_000, "ai-persist");

    public void async(String action, Runnable task) {
        Mono.fromRunnable(task)
                .subscribeOn(SCHEDULER)
                .doOnError(e -> log.warn("[ai-persist] {} 失败", action, e))
                .onErrorResume(e -> Mono.empty())
                .subscribe();
    }
}
