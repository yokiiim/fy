package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.common.util.CacheTtl;
import com.fy.course.entity.Course;
import com.fy.course.mapper.CourseMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 课程服务
 * 演示 Redis 三种典型用法：
 *   1. 缓存热点数据（String）
 *   2. 排行榜（ZSet）
 *   3. 防缓存穿透（空值缓存）+ 防缓存击穿（互斥锁重建）
 */
@Slf4j
@Service
public class CourseService {

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private CourseBloomFilter courseBloomFilter;

    /**
     * 互斥锁用 StringRedisTemplate：value 是纯字符串，
     * 便于 Lua 脚本按原样比较锁标识（自定义 RedisTemplate 会把 String 序列化成带引号的 JSON）
     */
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private static final String COURSE_CACHE_KEY = "course:detail:";
    private static final String HOT_RANK_KEY = "course:hot:rank";
    private static final String COURSE_LOCK_KEY = "lock:course:detail:";

    /** 课程详情缓存基础 TTL：30 分钟 */
    private static final long COURSE_CACHE_BASE_SECONDS = 30 * 60;
    /** 空值缓存基础 TTL：5 分钟 */
    private static final long NULL_CACHE_BASE_SECONDS = 5 * 60;
    /** 课程详情 TTL 随机偏移：±5 分钟，打散失效时刻，缓解缓存雪崩 */
    private static final int COURSE_TTL_JITTER_SECONDS = 5 * 60;
    /** 空值标记 TTL 随机偏移：±1 分钟 */
    private static final int NULL_TTL_JITTER_SECONDS = 60;
    /** 预热每批处理条数 */
    private static final int WARM_UP_BATCH_SIZE = 100;
    /** 预热批次间隔，避免启动瞬间把数据库和 Redis 打满 */
    private static final long WARM_UP_BATCH_INTERVAL_MILLIS = 50;

    /**
     * 课程总数（管理端统计用）
     */
    public long countAll() {
        Long total = courseMapper.selectCount(null);
        return total == null ? 0 : total;
    }

    /** 锁的自动过期时间，防止持锁线程宕机后死锁 */
    private static final long LOCK_TTL_SECONDS = 10;
    /** 没抢到锁的线程最多等待 20 次 × 50ms = 1 秒 */
    private static final int WAIT_RETRY_TIMES = 20;
    private static final long WAIT_INTERVAL_MILLIS = 50;

    /** 释放锁的 Lua 脚本：只有锁的值是自己的才删除，避免误删别人的锁 */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    /**
     * 课程详情（缓存 + 空值防穿透 + 互斥锁防击穿）
     */
    public Course getById(Long id) {
        String key = COURSE_CACHE_KEY + id;

        // 0. 布隆过滤器：判定「一定不存在」时直接拒绝，连缓存都不用查
        if (!courseBloomFilter.mightContain(id)) {
            throw new BizException("课程不存在");
        }

        // 1. 先查缓存
        Course cached = readCache(key);
        if (cached != null) {
            return cached;
        }

        // 2. 缓存未命中，抢互斥锁，只让一个请求去查库回填
        String lockKey = COURSE_LOCK_KEY + id;
        String lockValue = UUID.randomUUID().toString();
        if (!tryLock(lockKey, lockValue)) {
            // 3. 没抢到锁：等待持锁线程把缓存写好，而不是自己再去查库
            return waitForCache(key, id);
        }

        try {
            // 4. 双重检查：持锁期间可能已被上一个线程回填
            cached = readCache(key);
            if (cached != null) {
                return cached;
            }

            Course course = courseMapper.selectById(id);
            if (course == null) {
                // 缓存空值 5 分钟（±1 分钟随机），防止恶意请求不存在的 ID（防穿透）
                redisTemplate.opsForValue().set(key, "NULL",
                        CacheTtl.withJitter(NULL_CACHE_BASE_SECONDS, NULL_TTL_JITTER_SECONDS), TimeUnit.SECONDS);
                throw new BizException("课程不存在");
            }

            // 5. 写入缓存 30 分钟（±5 分钟随机，避免同时失效）
            redisTemplate.opsForValue().set(key, course,
                    CacheTtl.withJitter(COURSE_CACHE_BASE_SECONDS, COURSE_TTL_JITTER_SECONDS), TimeUnit.SECONDS);
            return course;
        } finally {
            unlock(lockKey, lockValue);
        }
    }

    /**
     * 读缓存：命中返回对象，命中空值标记抛业务异常，未命中返回 null
     */
    private Course readCache(String key) {
        Object cached = redisTemplate.opsForValue().get(key);
        if (cached == null) {
            return null;
        }
        if ("NULL".equals(cached)) {
            throw new BizException("课程不存在");
        }
        return (Course) cached;
    }

    /**
     * 尝试加锁：SETNX + 过期时间，一条命令原子完成
     */
    private boolean tryLock(String lockKey, String lockValue) {
        Boolean success = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey, lockValue, LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(success);
    }

    /**
     * 释放锁：Lua 脚本保证「判断锁标识 + 删除」的原子性
     */
    private void unlock(String lockKey, String lockValue) {
        stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(lockKey), lockValue);
    }

    /**
     * 自旋等待缓存被持锁线程写好；超时则降级直接查库，避免请求长时间挂起
     */
    private Course waitForCache(String key, Long id) {
        for (int i = 0; i < WAIT_RETRY_TIMES; i++) {
            try {
                Thread.sleep(WAIT_INTERVAL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            Course cached = readCache(key);
            if (cached != null) {
                return cached;
            }
        }

        Course course = courseMapper.selectById(id);
        if (course == null) {
            throw new BizException("课程不存在");
        }
        return course;
    }

    /**
     * 缓存预热：应用启动时把已上架课程分批写入缓存
     * 启动阶段流量不必全部回源数据库；分批 + 间隔避免瞬间打满 DB 和 Redis
     */
    public void warmUpCache() {
        int pageNum = 1;
        int total = 0;
        while (true) {
            Page<Course> page = courseMapper.selectPage(new Page<>(pageNum, WARM_UP_BATCH_SIZE),
                    new LambdaQueryWrapper<Course>().eq(Course::getStatus, 2));
            List<Course> records = page.getRecords();
            if (records.isEmpty()) {
                break;
            }
            for (Course course : records) {
                redisTemplate.opsForValue().set(COURSE_CACHE_KEY + course.getId(), course,
                        CacheTtl.withJitter(COURSE_CACHE_BASE_SECONDS, COURSE_TTL_JITTER_SECONDS), TimeUnit.SECONDS);
            }
            total += records.size();
            if (pageNum >= page.getPages()) {
                break;
            }
            pageNum++;
            try {
                Thread.sleep(WARM_UP_BATCH_INTERVAL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        log.info("课程缓存预热完成，共写入 {} 条", total);
    }

    /**
     * 重建课程布隆过滤器：把所有课程 ID 写进位数组
     * 运行期新增课程时还需要额外调用 CourseBloomFilter.add()
     */
    public void rebuildBloomFilter() {
        List<Course> courses = courseMapper.selectList(
                new LambdaQueryWrapper<Course>().select(Course::getId));
        for (Course course : courses) {
            courseBloomFilter.add(course.getId());
        }
        log.info("课程布隆过滤器重建完成，共 {} 条", courses.size());
    }

    /**
     * 分页查询课程列表（只查已上架）
     */
    public Page<Course> pageList(int pageNum, int pageSize) {
        return pageList(pageNum, pageSize, 2);
    }

    /**
     * 分页查询课程列表（可按状态筛选，传 null 查全部）
     * 管理端用这个
     */
    public Page<Course> pageList(int pageNum, int pageSize, Integer status) {
        return pageList(pageNum, pageSize, status, null);
    }

    /**
     * 分页查询课程列表（状态 + 关键词，管理端）
     */
    public Page<Course> pageList(int pageNum, int pageSize, Integer status, String keyword) {
        Page<Course> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<Course> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(Course::getStatus, status);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.like(Course::getName, keyword.trim());
        }
        wrapper.orderByDesc(Course::getCreateTime);
        return courseMapper.selectPage(page, wrapper);
    }

    /**
     * 课程搜索（关键词 + 三级分类 + 授课方式，只查已上架）
     */
    public Page<Course> search(int pageNum, int pageSize, String keyword,
                               Long firstCateId, Long secondCateId, Long thirdCateId,
                               Integer courseMode) {
        Page<Course> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<Course> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Course::getStatus, 2);
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Course::getName, kw).or().like(Course::getIntro, kw));
        }
        if (firstCateId != null) wrapper.eq(Course::getFirstCateId, firstCateId);
        if (secondCateId != null) wrapper.eq(Course::getSecondCateId, secondCateId);
        if (thirdCateId != null) wrapper.eq(Course::getThirdCateId, thirdCateId);
        if (courseMode != null) wrapper.eq(Course::getCourseMode, courseMode);
        wrapper.orderByDesc(Course::getCreateTime);
        return courseMapper.selectPage(page, wrapper);
    }

    /**
     * 记录一次学习行为 → 更新热门课程排行榜（ZSet）
     */
    public void recordStudy(Long courseId) {
        // ZINCRBY：给课程的分数 +1
        redisTemplate.opsForZSet().incrementScore(HOT_RANK_KEY, courseId, 1);
    }

    /**
     * 获取热门课程 Top N（按学习次数倒序）
     */
    public Set<ZSetOperations.TypedTuple<Object>> getHotRank(int topN) {
        // ZREVRANGE：取分数最高的前 N 个
        return redisTemplate.opsForZSet()
                .reverseRangeWithScores(HOT_RANK_KEY, 0, topN - 1);
    }

    /**
     * 学习人数 -1（管理员退款后调用）
     */
    public void decreaseStudentCount(Long id) {
        Course course = courseMapper.selectById(id);
        if (course != null && course.getStudentCount() != null && course.getStudentCount() > 0) {
            course.setStudentCount(course.getStudentCount() - 1);
            courseMapper.updateById(course);
            redisTemplate.delete(COURSE_CACHE_KEY + id);
        }
    }

    /**
     * 学习人数 +1（支付成功后调用）
     * 更新数据库后删除缓存，下次查询重新加载
     */
    public void increaseStudentCount(Long id) {
        Course course = courseMapper.selectById(id);
        if (course != null) {
            course.setStudentCount((course.getStudentCount() == null ? 0 : course.getStudentCount()) + 1);
            courseMapper.updateById(course);
            redisTemplate.delete(COURSE_CACHE_KEY + id);
        }
    }

    /**
     * 课程上架/下架（更新后清除缓存）
     */
    public void updateStatus(Long id, Integer status) {
        Course course = new Course();
        course.setId(id);
        course.setStatus(status);
        courseMapper.updateById(course);
        redisTemplate.delete(COURSE_CACHE_KEY + id);
    }
}
