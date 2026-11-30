package com.fy.config;

import com.fy.course.service.CourseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时预热课程缓存
 * 应用启动完成后执行一次，把已上架课程写进 Redis
 */
@Slf4j
@Component
public class CacheWarmUpRunner implements ApplicationRunner {

    @Autowired
    private CourseService courseService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            // 先建布隆过滤器，再预热缓存
            courseService.rebuildBloomFilter();
            courseService.warmUpCache();
        } catch (Exception e) {
            // 预热失败不影响应用启动，后续请求走正常回源逻辑
            log.warn("课程缓存预热失败：{}", e.getMessage());
        }
    }
}
