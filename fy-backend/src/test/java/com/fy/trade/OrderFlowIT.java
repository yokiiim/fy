package com.fy.trade;

import com.fy.common.exception.BizException;
import com.fy.course.service.CourseBloomFilter;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.service.TradeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 交易链路集成测试：真实 Spring 容器 + 真实 MySQL/Redis 容器
 *
 * 覆盖：下单落库、重复下单拦截、支付生成课表、学习人数、越权、退款回收、超时关闭。
 * 每个用例前清空业务表并 flush Redis，保证用例之间互不影响。
 *
 * 运行：mvn test -Dtest=OrderFlowIT
 */
@SpringBootTest(properties = {
        // 测试不调用大模型，仅需占位，避免占位符解析失败
        "spring.ai.dashscope.api-key=test-key",
        "spring.ai.openai.api-key=test-key"
})
@Testcontainers
class OrderFlowIT {

    private static final Long USER_ID = 7L;

    private static final Long OTHER_USER_ID = 8L;

    private static final Long COURSE_ID = 1L;

    private static final int PRICE = 19900;

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("fy_db")
            .withUsername("fy")
            .withPassword("fy123456")
            .withCopyFileToContainer(MountableFile.forClasspathResource("init.sql"),
                    "/docker-entrypoint-initdb.d/01-init.sql");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    private TradeService tradeService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private CourseBloomFilter courseBloomFilter;

    @BeforeEach
    void resetEnvironment() {
        for (String table : List.of("trade_pay_order", "trade_order_detail", "trade_order",
                "learning_lesson", "learning_record", "message",
                "course_catalogue", "course_content", "course_info", "user_info")) {
            this.jdbc.execute("DELETE FROM " + table);
        }
        this.redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.flushDb();
            return null;
        });
    }

    @Test
    @DisplayName("集成-01 下单写入待支付订单与明细")
    void 下单写入订单与明细() {
        seed(2);

        TradeOrder order = this.tradeService.createOrder(USER_ID, COURSE_ID);

        assertThat(order.getId()).isPositive();
        assertThat(order.getStatus()).isEqualTo(1);
        assertThat(order.getTotalAmount()).isEqualTo(PRICE);
        assertThat(order.getRealAmount()).isEqualTo(PRICE);

        Map<String, Object> detail = this.jdbc.queryForMap(
                "SELECT item_id, item_name, price, real_pay_amount FROM trade_order_detail WHERE order_id = ?",
                order.getId());
        assertThat(((Number) detail.get("item_id")).longValue()).isEqualTo(COURSE_ID);
        assertThat(detail.get("item_name")).isEqualTo("集成测试课程");
        assertThat(((Number) detail.get("price")).intValue()).isEqualTo(PRICE);
        assertThat(((Number) detail.get("real_pay_amount")).intValue()).isEqualTo(PRICE);
    }

    @Test
    @DisplayName("集成-02 同一课程存在待支付订单时禁止重复下单")
    void 重复下单被拦截() {
        seed(2);
        this.tradeService.createOrder(USER_ID, COURSE_ID);

        assertThatThrownBy(() -> this.tradeService.createOrder(USER_ID, COURSE_ID))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("待支付订单");

        Integer count = this.jdbc.queryForObject(
                "SELECT COUNT(*) FROM trade_order WHERE user_id = ?", Integer.class, USER_ID);
        assertThat(count).isEqualTo(1);
    }

    @Test
    @DisplayName("集成-03 未上架课程不可下单")
    void 未上架课程不可下单() {
        seed(1);

        assertThatThrownBy(() -> this.tradeService.createOrder(USER_ID, COURSE_ID))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("课程未上架");
    }

    @Test
    @DisplayName("集成-04 支付成功生成课表、写入支付流水、学习人数加一")
    void 支付生成课表并增加学习人数() {
        seed(2);
        TradeOrder order = this.tradeService.createOrder(USER_ID, COURSE_ID);

        this.tradeService.pay(order.getId(), USER_ID, "mock");

        Integer status = this.jdbc.queryForObject(
                "SELECT status FROM trade_order WHERE id = ?", Integer.class, order.getId());
        assertThat(status).isEqualTo(2);

        Integer payCount = this.jdbc.queryForObject(
                "SELECT COUNT(*) FROM trade_pay_order WHERE biz_order_no = ? AND status = 3",
                Integer.class, order.getId());
        assertThat(payCount).isEqualTo(1);

        // 课表按真实目录小节生成：两个小节 12、13
        List<Long> sectionIds = this.jdbc.queryForList(
                "SELECT section_id FROM learning_lesson WHERE user_id = ? AND course_id = ? ORDER BY section_id",
                Long.class, USER_ID, COURSE_ID);
        assertThat(sectionIds).containsExactly(12L, 13L);

        Integer studentCount = this.jdbc.queryForObject(
                "SELECT student_count FROM course_info WHERE id = ?", Integer.class, COURSE_ID);
        assertThat(studentCount).isEqualTo(1);

        Integer unread = this.jdbc.queryForObject(
                "SELECT COUNT(*) FROM message WHERE to_user_id = ? AND deleted = 0",
                Integer.class, USER_ID);
        assertThat(unread).isEqualTo(1);
    }

    @Test
    @DisplayName("集成-05 已购买课程再次下单被拦截")
    void 已购课程不可重复下单() {
        seed(2);
        TradeOrder order = this.tradeService.createOrder(USER_ID, COURSE_ID);
        this.tradeService.pay(order.getId(), USER_ID, "mock");

        assertThatThrownBy(() -> this.tradeService.createOrder(USER_ID, COURSE_ID))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已购买");
    }

    @Test
    @DisplayName("集成-06 越权支付与越权查询被拒绝")
    void 越权操作订单被拒绝() {
        seed(2);
        TradeOrder order = this.tradeService.createOrder(USER_ID, COURSE_ID);

        assertThatThrownBy(() -> this.tradeService.pay(order.getId(), OTHER_USER_ID, "mock"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权操作");

        assertThatThrownBy(() -> this.tradeService.getOrder(order.getId(), OTHER_USER_ID))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权查看");

        // 越权失败后订单仍为待支付
        Integer status = this.jdbc.queryForObject(
                "SELECT status FROM trade_order WHERE id = ?", Integer.class, order.getId());
        assertThat(status).isEqualTo(1);
    }

    @Test
    @DisplayName("集成-07 管理员退款回收课表与学习人数")
    void 退款回收课表与学习人数() {
        seed(2);
        TradeOrder order = this.tradeService.createOrder(USER_ID, COURSE_ID);
        this.tradeService.pay(order.getId(), USER_ID, "mock");

        this.tradeService.adminRefundOrder(order.getId());

        Integer status = this.jdbc.queryForObject(
                "SELECT status FROM trade_order WHERE id = ?", Integer.class, order.getId());
        assertThat(status).isEqualTo(5);

        // 课表是逻辑删除，统计未删除记录即可代表「学习权限已回收」
        Integer lessons = this.jdbc.queryForObject(
                "SELECT COUNT(*) FROM learning_lesson WHERE user_id = ? AND course_id = ? AND deleted = 0",
                Integer.class, USER_ID, COURSE_ID);
        assertThat(lessons).isZero();

        Integer studentCount = this.jdbc.queryForObject(
                "SELECT student_count FROM course_info WHERE id = ?", Integer.class, COURSE_ID);
        assertThat(studentCount).isZero();
    }

    @Test
    @DisplayName("集成-08 超时未支付订单被自动关闭")
    void 超时订单自动关闭() {
        seed(2);
        TradeOrder order = this.tradeService.createOrder(USER_ID, COURSE_ID);
        // 把下单时间改到 30 分钟前，模拟超时
        this.jdbc.update("UPDATE trade_order SET create_time = DATE_SUB(NOW(), INTERVAL 30 MINUTE) WHERE id = ?",
                order.getId());

        int closed = this.tradeService.closeTimeoutOrders(15);

        assertThat(closed).isEqualTo(1);
        Map<String, Object> row = this.jdbc.queryForMap(
                "SELECT status, close_time FROM trade_order WHERE id = ?", order.getId());
        assertThat(((Number) row.get("status")).intValue()).isEqualTo(3);
        assertThat(row.get("close_time")).isNotNull();
    }

    /**
     * 准备基础数据：两个学员 + 一门课程（含两个真实小节）
     */
    private void seed(int courseStatus) {
        this.jdbc.update("INSERT INTO user_info(id, username, password, phone, nickname, role, status) "
                + "VALUES (?, ?, ?, ?, ?, 2, 1)", USER_ID, "stu7", "x", "13911110007", "学员七");
        this.jdbc.update("INSERT INTO user_info(id, username, password, phone, nickname, role, status) "
                + "VALUES (?, ?, ?, ?, ?, 2, 1)", OTHER_USER_ID, "stu8", "x", "13911110008", "学员八");
        this.jdbc.update("INSERT INTO course_info(id, name, price, status, section_num) VALUES (?, ?, ?, ?, 2)",
                COURSE_ID, "集成测试课程", PRICE, courseStatus);
        // 直接写库绕过了应用层的布隆过滤器登记，这里补登记，否则 getById 会被判定为「一定不存在」
        this.courseBloomFilter.add(COURSE_ID);
        this.jdbc.update("INSERT INTO course_catalogue(id, course_id, name, cata_type, parent_id, sort, free) "
                + "VALUES (11, ?, '第一章', 1, 0, 1, 0)", COURSE_ID);
        this.jdbc.update("INSERT INTO course_catalogue(id, course_id, name, cata_type, parent_id, sort, duration, free) "
                + "VALUES (12, ?, '第一节', 2, 11, 1, 600, 1)", COURSE_ID);
        this.jdbc.update("INSERT INTO course_catalogue(id, course_id, name, cata_type, parent_id, sort, duration, free) "
                + "VALUES (13, ?, '第二节', 2, 11, 2, 600, 0)", COURSE_ID);
    }
}
