package com.fy.ai.tools;

import com.fy.ai.constants.Constant;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.service.TradeService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 下单工具单元测试：验证身份透传与订单号序列化
 *
 * 不用 Mockito 的原因：JDK 24 下 Mockito 无法内联 mock 具体类（如 TradeService），
 * 这里用手写假实现，测试更快也更稳。
 */
class CourseActionToolsTest {

    @Test
    @DisplayName("下单工具用上下文中的用户身份，订单号按字符串返回")
    void 下单工具返回字符串订单号() {
        AtomicReference<Long> passedUserId = new AtomicReference<>();
        AtomicReference<Long> passedCourseId = new AtomicReference<>();

        TradeService fakeTradeService = new TradeService() {
            @Override
            public TradeOrder createOrder(Long userId, Long courseId) {
                passedUserId.set(userId);
                passedCourseId.set(courseId);
                TradeOrder order = new TradeOrder();
                order.setId(1234567890123456789L);
                order.setTotalAmount(19900);
                order.setRealAmount(19900);
                order.setStatus(1);
                return order;
            }
        };
        CourseActionTools tools = new CourseActionTools(null, fakeTradeService);

        ToolContext toolContext = new ToolContext(Map.of(
                Constant.USER_ID, 7L,
                Constant.ROLE, 2,
                Constant.SESSION_ID, "s-1",
                Constant.REQUEST_ID, "r-1"));

        Map<String, Object> result = tools.createCourseOrder(9L, toolContext);

        // 身份必须来自 ToolContext，而不是前端入参
        assertThat(passedUserId.get()).isEqualTo(7L);
        assertThat(passedCourseId.get()).isEqualTo(9L);
        // 雪花 ID 超出 JS 安全整数范围，必须是字符串，避免前端精度丢失
        assertThat(result.get("orderId")).isEqualTo("1234567890123456789");
        assertThat(result.get("totalAmount")).isEqualTo(19900);
        assertThat(result.get("status")).isEqualTo(1);
    }
}
