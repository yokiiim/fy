package com.fy.trade.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.service.TradeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 交易接口
 * 下单人身份统一取自 JWT，不接受前端传入 userId。
 */
@Tag(name = "交易模块", description = "下单、支付、订单查询")
@RestController
@RequestMapping("/api/trade")
public class TradeController {

    @Autowired
    private TradeService tradeService;

    @Operation(summary = "下单", description = "生成订单（支持优惠券抵扣），返回订单信息")
    @PostMapping("/order")
    public Result<TradeOrder> createOrder(
            @Parameter(description = "课程ID") @RequestParam Long courseId,
            @Parameter(description = "优惠券ID（用户券，可不传）") @RequestParam(required = false) Long userCouponId) {
        return Result.success(tradeService.createOrder(UserContext.requireUserId(), courseId, userCouponId));
    }

    @Operation(summary = "模拟支付", description = "模拟支付订单，支付成功后生成课表")
    @PostMapping("/pay/{orderId}")
    public Result<Void> pay(@Parameter(description = "订单号") @PathVariable Long orderId,
                            @Parameter(description = "支付渠道") @RequestParam(required = false) String channel) {
        tradeService.pay(orderId, UserContext.requireUserId(), channel);
        return Result.success();
    }

    @Operation(summary = "查询订单", description = "根据订单号查询订单详情")
    @GetMapping("/order/{orderId}")
    public Result<TradeOrder> getOrder(@Parameter(description = "订单号") @PathVariable Long orderId) {
        return Result.success(tradeService.getOrder(orderId, UserContext.requireUserId()));
    }

    @Operation(summary = "我的订单", description = "查询当前登录学员的全部订单")
    @GetMapping("/orders")
    public Result<List<TradeOrder>> myOrders() {
        return Result.success(tradeService.myOrders(UserContext.requireUserId()));
    }
}
