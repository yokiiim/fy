package com.fy.trade.service;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.service.CourseService;
import com.fy.learning.service.LearningService;
import com.fy.message.service.MessageService;
import com.fy.promotion.service.CouponService;
import com.fy.trade.entity.TradeOrder;
import com.fy.trade.entity.TradeOrderDetail;
import com.fy.trade.entity.TradePayOrder;
import com.fy.trade.mapper.TradeOrderDetailMapper;
import com.fy.trade.mapper.TradeOrderMapper;
import com.fy.trade.mapper.TradePayOrderMapper;
import com.fy.user.entity.User;
import com.fy.user.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 交易服务：下单 → 模拟支付 → 生成课表
 * 跨包只通过 Service 交互（CourseService / LearningService），不直接访问它们的 Mapper
 */
@Slf4j
@Service
public class TradeService {

    @Autowired
    private TradeOrderMapper orderMapper;

    @Autowired
    private TradeOrderDetailMapper orderDetailMapper;

    @Autowired
    private TradePayOrderMapper payOrderMapper;

    @Autowired
    private CourseService courseService;

    @Autowired
    private LearningService learningService;

    @Autowired
    private CouponService couponService;

    @Autowired
    private UserService userService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private OrderTimeoutRedisService orderTimeoutRedisService;

    /**
     * 下单（生成订单 + 明细）
     */
    public TradeOrder createOrder(Long userId, Long courseId) {
        return createOrder(userId, courseId, null);
    }

    /**
     * 下单（可指定优惠券抵扣）
     */
    @Transactional
    public TradeOrder createOrder(Long userId, Long courseId, Long userCouponId) {
        Course course = courseService.getById(courseId);   // 课程不存在会抛异常
        if (course.getStatus() == null || course.getStatus() != 2) {
            throw new BizException("课程未上架");
        }
        if (learningService.hasPurchased(userId, courseId)) {
            throw new BizException("已购买该课程，无需重复下单");
        }
        // 同一课程存在待支付订单时不允许重复下单，避免重复占用优惠券
        List<Long> pendingOrderIds = orderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getUserId, userId)
                        .eq(TradeOrder::getStatus, 1))
                .stream().map(TradeOrder::getId).toList();
        if (!pendingOrderIds.isEmpty()) {
            Long pending = orderDetailMapper.selectCount(new LambdaQueryWrapper<TradeOrderDetail>()
                    .in(TradeOrderDetail::getOrderId, pendingOrderIds)
                    .eq(TradeOrderDetail::getItemType, 1)
                    .eq(TradeOrderDetail::getItemId, courseId));
            if (pending != null && pending > 0) {
                throw new BizException("该课程已有待支付订单，请先完成支付或等待订单关闭");
            }
        }

        int price = course.getPrice() == null ? 0 : course.getPrice();

        int discount = 0;
        if (userCouponId != null) {
            discount = couponService.useCoupon(userId, userCouponId, price);
        }
        int realAmount = price - discount;

        long orderId = IdUtil.getSnowflakeNextId();
        TradeOrder order = new TradeOrder();
        order.setId(orderId);
        order.setUserId(userId);
        order.setOrderType(1);          // 课程订单
        order.setStatus(1);             // 待支付
        order.setTotalAmount(price);
        order.setRealAmount(realAmount);
        order.setDiscountAmount(discount);
        if (userCouponId != null) {
            order.setCouponIds(String.valueOf(userCouponId));
        }
        orderMapper.insert(order);

        TradeOrderDetail detail = new TradeOrderDetail();
        detail.setOrderId(orderId);
        detail.setUserId(userId);
        detail.setItemType(1);          // 课程
        detail.setItemId(courseId);
        detail.setItemName(course.getName());
        detail.setItemCoverUrl(course.getCover());
        detail.setPrice(price);
        detail.setDiscountAmount(discount);
        detail.setRealPayAmount(realAmount);
        orderDetailMapper.insert(detail);

        // 写入 Redis ZSet：到期时间 → 订单号，供定时任务扫描
        orderTimeoutRedisService.add(orderId);

        return order;
    }

    /**
     * 模拟支付（生成支付流水 → 更新订单 → 生成课表）
     */
    public void pay(Long orderId, Long userId, String channel) {
        TradeOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            throw new BizException("无权操作该订单");
        }
        if (order.getStatus() != 1) {
            throw new BizException("订单状态异常，无法支付");
        }

        // 1. 生成支付流水（模拟成功）
        long payId = IdUtil.getSnowflakeNextId();
        TradePayOrder payOrder = new TradePayOrder();
        payOrder.setId(payId);
        payOrder.setBizOrderNo(orderId);
        payOrder.setBizPayChannel(channel == null || channel.isEmpty() ? "mock" : channel);
        payOrder.setAmount(order.getRealAmount());
        payOrder.setStatus(3);          // 成功
        payOrder.setPaySuccessTime(LocalDateTime.now());
        payOrder.setResultCode("SUCCESS");
        payOrder.setResultMsg("模拟支付成功");
        payOrderMapper.insert(payOrder);

        // 2. 更新订单为已支付
        order.setStatus(2);
        order.setPayChannel(payOrder.getBizPayChannel());
        order.setPayTime(LocalDateTime.now());
        orderMapper.updateById(order);

        // 已支付，从超时集合中移除
        orderTimeoutRedisService.remove(orderId);

        // 3. 生成课表 + 学习人数 +1
        TradeOrderDetail detail = orderDetailMapper.selectOne(new LambdaQueryWrapper<TradeOrderDetail>()
                .eq(TradeOrderDetail::getOrderId, orderId));
        if (detail != null) {
            Long courseId = detail.getItemId();
            Course course = courseService.getById(courseId);
            int sectionNum = course.getSectionNum() == null ? 0 : course.getSectionNum();
            learningService.generateLessons(order.getUserId(), courseId, sectionNum);
            courseService.increaseStudentCount(courseId);
            messageService.send(null, order.getUserId(), 1, "支付成功",
                    "你已成功购买《" + detail.getItemName() + "》，快去学习吧。");
        }
    }

    /**
     * 关闭超时未支付的订单（默认 15 分钟），并归还下单时占用的优惠券
     * 这是「扫 MySQL」的兜底实现，与 ZSet 版本二选一即可
     */
    @Transactional
    public int closeTimeoutOrders(int timeoutMinutes) {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<TradeOrder> expired = orderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getStatus, 1)
                .lt(TradeOrder::getCreateTime, deadline));
        for (TradeOrder order : expired) {
            order.setStatus(3);
            order.setCloseTime(LocalDateTime.now());
            order.setMessage("超时未支付，系统自动关闭");
            orderMapper.updateById(order);
            orderTimeoutRedisService.remove(order.getId());
            releaseOrderCoupon(order);
        }
        return expired.size();
    }

    /**
     * ZSet 版超时关闭：只处理 Redis 里已经到期的订单号
     * 先 ZREM 抢占，删除成功才继续处理，多实例部署时不会重复关闭
     */
    @Transactional
    public int closeTimeoutOrdersFromRedis(int limit) {
        int closed = 0;
        for (String idText : orderTimeoutRedisService.pollExpired(limit)) {
            Long orderId;
            try {
                orderId = Long.valueOf(idText);
            } catch (NumberFormatException e) {
                log.warn("超时集合中存在非法订单号：{}", idText);
                orderTimeoutRedisService.removeMember(idText);
                continue;
            }

            // ZREM 真正删掉才继续处理，已被其他线程/实例处理则跳过
            if (!orderTimeoutRedisService.removeAndCheck(orderId)) {
                continue;
            }

            TradeOrder order = orderMapper.selectById(orderId);
            if (order == null || order.getStatus() == null || order.getStatus() != 1) {
                continue;
            }
            order.setStatus(3);
            order.setCloseTime(LocalDateTime.now());
            order.setMessage("超时未支付，系统自动关闭（ZSet）");
            orderMapper.updateById(order);
            releaseOrderCoupon(order);
            closed++;
        }
        return closed;
    }

    /**
     * 查询订单（仅下单人本人可见）
     */
    public TradeOrder getOrder(Long orderId, Long userId) {
        TradeOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            throw new BizException("无权查看该订单");
        }
        return order;
    }

    /**
     * 我的订单列表（附带课程信息）
     */
    public List<TradeOrder> myOrders(Long userId) {
        List<TradeOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getUserId, userId)
                .orderByDesc(TradeOrder::getCreateTime));
        if (orders.isEmpty()) {
            return orders;
        }
        List<Long> orderIds = orders.stream().map(TradeOrder::getId).toList();
        Map<Long, TradeOrderDetail> detailMap = orderDetailMapper.selectList(
                        new LambdaQueryWrapper<TradeOrderDetail>()
                                .in(TradeOrderDetail::getOrderId, orderIds))
                .stream()
                .collect(Collectors.toMap(TradeOrderDetail::getOrderId, d -> d, (a, b) -> a));
        for (TradeOrder order : orders) {
            TradeOrderDetail detail = detailMap.get(order.getId());
            if (detail != null) {
                order.setCourseId(detail.getItemId());
                order.setCourseName(detail.getItemName());
                order.setCourseCover(detail.getItemCoverUrl());
            }
        }
        return orders;
    }

    /**
     * 全平台订单统计（管理端概览用）
     */
    public Map<String, Object> orderStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("orderCount", orderMapper.countAll());
        stats.put("paidOrderCount", orderMapper.countByStatus(2));
        stats.put("paidAmount", orderMapper.sumPaidAmount());
        stats.put("pendingPayCount", orderMapper.countByStatus(1));
        stats.put("refundingCount", orderMapper.countByStatus(6));
        return stats;
    }

    /**
     * 全平台订单分页（管理端用），附带课程快照与下单人信息
     * keyword 支持订单号 / 用户昵称 / 手机号模糊匹配
     */
    public Page<TradeOrder> pageAllOrders(int pageNum, int pageSize, Integer status,
                                         String keyword, LocalDateTime startTime, LocalDateTime endTime) {
        Page<TradeOrder> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<TradeOrder> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(TradeOrder::getStatus, status);
        }
        if (startTime != null) {
            wrapper.ge(TradeOrder::getCreateTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(TradeOrder::getCreateTime, endTime);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            List<Long> userIds = userService.searchIdsByKeyword(kw);
            wrapper.and(w -> {
                try {
                    w.like(TradeOrder::getId, Long.parseLong(kw));
                } catch (NumberFormatException e) {
                    // 非纯数字关键词不按订单号匹配
                }
                if (!userIds.isEmpty()) {
                    w.or().in(TradeOrder::getUserId, userIds);
                }
            });
        }
        wrapper.orderByDesc(TradeOrder::getCreateTime);
        Page<TradeOrder> result = orderMapper.selectPage(page, wrapper);
        List<TradeOrder> orders = result.getRecords();
        if (orders.isEmpty()) {
            return result;
        }
        // 填充课程快照（来自订单明细）
        List<Long> orderIds = orders.stream().map(TradeOrder::getId).toList();
        Map<Long, TradeOrderDetail> detailMap = orderDetailMapper.selectList(
                        new LambdaQueryWrapper<TradeOrderDetail>()
                                .in(TradeOrderDetail::getOrderId, orderIds))
                .stream()
                .collect(Collectors.toMap(TradeOrderDetail::getOrderId, d -> d, (a, b) -> a));
        // 填充下单人信息（来自用户表）
        List<Long> userIds = orders.stream().map(TradeOrder::getUserId).distinct().toList();
        Map<Long, User> userMap = userService.getMapByIds(userIds);
        for (TradeOrder order : orders) {
            TradeOrderDetail detail = detailMap.get(order.getId());
            if (detail != null) {
                order.setCourseId(detail.getItemId());
                order.setCourseName(detail.getItemName());
                order.setCourseCover(detail.getItemCoverUrl());
            }
            User user = userMap.get(order.getUserId());
            if (user != null) {
                order.setUserName(user.getNickname());
                order.setUserPhone(user.getPhone());
            }
        }
        return result;
    }

    /**
     * 管理员关闭待支付订单（归还优惠券）
     */
    @Transactional
    public void adminCloseOrder(Long orderId) {
        TradeOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (order.getStatus() != 1) {
            throw new BizException("只有待支付订单可以关闭");
        }
        order.setStatus(3);
        order.setCloseTime(LocalDateTime.now());
        order.setMessage("管理员关闭订单");
        orderMapper.updateById(order);
        orderTimeoutRedisService.remove(orderId);
        releaseOrderCoupon(order);
    }

    /**
     * 管理员退款（撤销课表、回退学习人数、归还优惠券、通知用户）
     */
    @Transactional
    public void adminRefundOrder(Long orderId) {
        TradeOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (order.getStatus() != 2) {
            throw new BizException("只有已支付订单可以退款");
        }
        order.setStatus(5);
        order.setCloseTime(LocalDateTime.now());
        order.setMessage("管理员退款");
        orderMapper.updateById(order);

        TradeOrderDetail detail = orderDetailMapper.selectOne(new LambdaQueryWrapper<TradeOrderDetail>()
                .eq(TradeOrderDetail::getOrderId, orderId));
        if (detail != null) {
            learningService.revokeLessons(order.getUserId(), detail.getItemId());
            courseService.decreaseStudentCount(detail.getItemId());
            messageService.send(null, order.getUserId(), 1, "订单已退款",
                    "订单《" + detail.getItemName() + "》已退款，课程学习权限已回收。");
        }
        releaseOrderCoupon(order);
    }

    /**
     * 归还订单占用的优惠券
     */
    private void releaseOrderCoupon(TradeOrder order) {
        if (order.getCouponIds() != null && !order.getCouponIds().isEmpty()) {
            try {
                couponService.releaseCoupon(Long.valueOf(order.getCouponIds()));
            } catch (NumberFormatException e) {
                log.warn("订单 {} 的优惠券 ID 无法解析: {}", order.getId(), order.getCouponIds());
            }
        }
    }
}
