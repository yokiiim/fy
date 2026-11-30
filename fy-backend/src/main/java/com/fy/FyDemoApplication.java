package com.fy;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 副业培训平台 - 单体简化版启动类
 *
 * @author fy
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.fy.**.mapper")   // 扫描所有模块的 Mapper 接口
public class FyDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(FyDemoApplication.class, args);
        System.out.println("\n========================================");
        System.out.println("  副业培训平台启动成功！");
        System.out.println("  接口地址: http://localhost:8080");
        System.out.println("========================================\n");
    }
}
