package com.fy.trade.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;

/**
 * 订单超时（ZSet 实现）
 * key = order:timeout，member = 订单 ID，score = 到期时间戳（毫秒）
 * 定时任务只取「score <= 当前时间」的订单，不必全表扫描 MySQL
 */
@Service
public class OrderTimeoutRedisService {

    private static final String TIMEOUT_KEY = "order:timeout";

    /** 待支付订单超时时间（分钟） */
    public static final int TIMEOUT_MINUTES = 15;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 下单时写入到期时间
     */
    public void add(Long orderId) {
        long score = LocalDateTime.now()
                .plusMinutes(TIMEOUT_MINUTES)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
        stringRedisTemplate.opsForZSet().add(TIMEOUT_KEY, String.valueOf(orderId), score);
    }

    /**
     * 支付成功 / 手动关闭时移除
     */
    public void remove(Long orderId) {
        stringRedisTemplate.opsForZSet().remove(TIMEOUT_KEY, String.valueOf(orderId));
    }

    /**
     * 抢占式移除：返回 true 表示本次调用真正删掉了这个成员
     * 多实例部署时用它避免同一个订单被重复关闭
     */
    public boolean removeAndCheck(Long orderId) {
        Long removed = stringRedisTemplate.opsForZSet().remove(TIMEOUT_KEY, String.valueOf(orderId));
        return removed != null && removed > 0;
    }

    /**
     * 按原始成员值移除（用于清理非法订单号）
     */
    public void removeMember(String member) {
        stringRedisTemplate.opsForZSet().remove(TIMEOUT_KEY, member);
    }

    /**
     * 取出已经到期的订单 ID
     */
    public Set<String> pollExpired(int limit) {
        Set<String> ids = stringRedisTemplate.opsForZSet()
                .rangeByScore(TIMEOUT_KEY, 0, System.currentTimeMillis(), 0, limit);
        return ids == null ? Set.of() : ids;
    }
}
