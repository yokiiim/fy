package com.fy.course.service;

import cn.hutool.crypto.digest.DigestUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 课程布隆过滤器：用 Redis Bitmap 实现，配合空值缓存一起防穿透
 * 4,194,304 bit ≈ 512KB，可容纳约 10 万个课程 ID，误判率约 0.1%
 */
@Component
public class CourseBloomFilter {

    private static final String BLOOM_KEY = "bloom:course:id";
    /** 位数组长度 2^22 */
    private static final int BIT_SIZE = 1 << 22;
    /** 每个 ID 计算 3 个位置 */
    private static final int HASH_TIMES = 3;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 加入一个课程 ID（启动重建、新建课程时调用）
     */
    public void add(Long courseId) {
        for (long offset : offsets(courseId)) {
            stringRedisTemplate.opsForValue().setBit(BLOOM_KEY, offset, true);
        }
    }

    /**
     * 判断课程 ID 是否可能存在
     * 返回 false：一定不存在，可直接拒绝；返回 true：可能存在，继续查缓存/数据库
     */
    public boolean mightContain(Long courseId) {
        for (long offset : offsets(courseId)) {
            Boolean bit = stringRedisTemplate.execute(
                    (RedisCallback<Boolean>) connection -> connection.stringCommands()
                            .getBit(BLOOM_KEY.getBytes(StandardCharsets.UTF_8), offset));
            if (!Boolean.TRUE.equals(bit)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 用 MD5 生成两个哈希值，再做双重哈希得到 3 个位下标
     */
    private long[] offsets(Long courseId) {
        String md5 = DigestUtil.md5Hex(String.valueOf(courseId));
        long h1 = Long.parseLong(md5.substring(0, 15), 16);
        long h2 = Long.parseLong(md5.substring(15, 30), 16);

        long[] result = new long[HASH_TIMES];
        for (int i = 0; i < HASH_TIMES; i++) {
            result[i] = Math.floorMod(h1 + i * h2, BIT_SIZE);
        }
        return result;
    }
}
