package com.fy.ai.tools;

import com.fy.ai.annotation.AgentTool;
import com.fy.ai.constants.Constant;
import com.fy.ai.context.ChatContext;
import com.fy.ai.enums.IdemScope;
import com.fy.course.service.FavoriteService;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.service.TradeService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 课程写操作工具：收藏、加购、下单
 *
 * 与 CourseTools（只读）分开注册，只挂到推荐智能体上，
 * 避免学习答疑场景误触发写操作。
 */
@Component
@RequiredArgsConstructor
public class CourseActionTools {

    private final FavoriteService favoriteService;

    private final TradeService tradeService;

    @AgentTool(readOnly = false, idempotent = true, requireConfirm = true,
            requiredRoles = {2, 3}, confirmText = "确认收藏该课程？")
    @Tool(description = Constant.Tools.FAVORITE_COURSE)
    public Map<String, Object> favoriteCourse(@ToolParam(description = Constant.ToolParams.COURSE_ID) Long courseId,
                                              ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);
        boolean favorited = this.favoriteService.addFavorite(context.safeUserId(), courseId);
        return Map.of("success", true, "courseId", courseId, "favorited", favorited);
    }

    @AgentTool(readOnly = false, idempotent = true, requireConfirm = true,
            requiredRoles = {2, 3}, confirmText = "确认将该课程加入购物车？")
    @Tool(description = Constant.Tools.ADD_COURSE_TO_CART)
    public Map<String, Object> addCourseToCart(@ToolParam(description = Constant.ToolParams.COURSE_ID) Long courseId,
                                               ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);
        this.favoriteService.addCart(context.safeUserId(), courseId);
        return Map.of("success", true, "courseId", courseId);
    }

    /**
     * 下单：只生成待支付订单，不自动扣款。
     * 幂等作用域为 BUSINESS：同一用户短时间内跨会话重复确认也只建一单；
     * 超出窗口（默认 10 分钟）视为新的购买意图，由 TradeService 的重复购买校验兜底。
     */
    @AgentTool(readOnly = false, idempotent = true, idemScope = IdemScope.BUSINESS, requireConfirm = true,
            requiredRoles = {2, 3}, confirmText = "确认购买该课程并生成订单？")
    @Tool(description = Constant.Tools.CREATE_COURSE_ORDER)
    public Map<String, Object> createCourseOrder(@ToolParam(description = Constant.ToolParams.COURSE_ID) Long courseId,
                                                 ToolContext toolContext) {
        ChatContext context = ChatContext.from(toolContext);
        TradeOrder order = this.tradeService.createOrder(context.safeUserId(), courseId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        // 雪花 ID 超出 JS 安全整数范围，必须按字符串返回
        result.put("orderId", String.valueOf(order.getId()));
        result.put("totalAmount", order.getTotalAmount());
        result.put("realAmount", order.getRealAmount());
        result.put("status", order.getStatus());
        result.put("tip", "订单已创建，请在「我的订单」中完成支付");
        return result;
    }
}
