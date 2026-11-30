package com.fy.trade.task;

import com.fy.trade.service.TradeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订单超时关闭任务
 * 两种实现并存，便于对比：
 *   1. ZSet：只处理 Redis 里已到期的订单号，扫描范围小
 *   2. MySQL 兜底：定期全表扫「待支付且超时」的订单，防止 Redis 丢数据
 */
@Slf4j
@Component
public class OrderTimeoutTask {

    /** 超时时间（分钟） */
    private static final int TIMEOUT_MINUTES = 15;

    @Autowired
    private TradeService tradeService;

    /**
     * ZSet 实现：每 30 秒取一批到期订单
     */
    @Scheduled(fixedDelay = 30_000, initialDelay = 15_000)
    public void closeTimeoutOrdersByZSet() {
        int closed = tradeService.closeTimeoutOrdersFromRedis(100);
        if (closed > 0) {
            log.info("ZSet 扫描：自动关闭超时未支付订单 {} 笔", closed);
        }
    }

    /**
     * MySQL 兜底：每 5 分钟扫一次数据库
     */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void closeTimeoutOrders() {
        int closed = tradeService.closeTimeoutOrders(TIMEOUT_MINUTES);
        if (closed > 0) {
            log.info("MySQL 兜底扫描：自动关闭超时未支付订单 {} 笔", closed);
        }
    }
}
