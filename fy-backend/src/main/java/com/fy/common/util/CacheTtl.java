package com.fy.common.util;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 缓存 TTL 工具
 * 给基础过期时间加随机偏移，把同一批 key 的失效时刻打散，缓解缓存雪崩
 */
public final class CacheTtl {

    private CacheTtl() {
    }

    /**
     * @param baseSeconds   基础过期时间（秒）
     * @param jitterSeconds 随机偏移上限（秒），实际范围为 [base - jitter, base + jitter]
     */
    public static long withJitter(long baseSeconds, int jitterSeconds) {
        return baseSeconds + ThreadLocalRandom.current().nextInt(-jitterSeconds, jitterSeconds + 1);
    }
}
