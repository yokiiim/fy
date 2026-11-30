package com.fy.learning.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 签到服务：用 Redis Bitmap 存每日签到，不建表
 * key = sign:{yyyyMM}:{userId}，第 N 天对应第 N-1 个 bit
 * 一个月最多 31 bit，只需 4 字节
 */
@Service
public class SignService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private static final String SIGN_KEY_PREFIX = "sign:";
    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyyMM");

    /**
     * 今日签到
     * @return true=首次签到，false=今天已经签过
     */
    public boolean sign(Long userId) {
        LocalDate today = LocalDate.now();
        String key = buildKey(userId, YearMonth.from(today));

        // SETBIT 返回该位原来的值：true 说明之前已签
        Boolean old = stringRedisTemplate.opsForValue()
                .setBit(key, today.getDayOfMonth() - 1, true);
        if (Boolean.TRUE.equals(old)) {
            return false;
        }

        // 首次签到时设置过期，留到月底后再自动清理
        stringRedisTemplate.expire(key, 45, TimeUnit.DAYS);
        return true;
    }

    /**
     * 查询某月签到情况
     */
    public Map<String, Object> monthSign(Long userId, YearMonth month) {
        String key = buildKey(userId, month);
        int days = month.lengthOfMonth();
        List<Integer> signedDays = new ArrayList<>();
        for (int day = 1; day <= days; day++) {
            final long offset = day - 1;
            Boolean bit = stringRedisTemplate.execute(
                    (RedisCallback<Boolean>) connection -> connection.stringCommands()
                            .getBit(key.getBytes(StandardCharsets.UTF_8), offset));
            if (Boolean.TRUE.equals(bit)) {
                signedDays.add(day);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("month", month.toString());
        result.put("signedDays", signedDays);
        result.put("count", signedDays.size());
        return result;
    }

    private String buildKey(Long userId, YearMonth month) {
        return SIGN_KEY_PREFIX + month.format(MONTH_FORMATTER) + ":" + userId;
    }
}
