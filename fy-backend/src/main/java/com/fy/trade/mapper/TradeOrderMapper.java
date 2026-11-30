package com.fy.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.trade.entity.TradeOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TradeOrderMapper extends BaseMapper<TradeOrder> {

    /** 有效订单总数 */
    @Select("SELECT COUNT(*) FROM trade_order WHERE deleted = 0")
    long countAll();

    /** 指定状态的订单数 */
    @Select("SELECT COUNT(*) FROM trade_order WHERE deleted = 0 AND status = #{status}")
    long countByStatus(@Param("status") int status);

    /** 已支付/已完成订单的实付金额合计（分） */
    @Select("SELECT IFNULL(SUM(real_amount), 0) FROM trade_order WHERE deleted = 0 AND status IN (2, 4)")
    long sumPaidAmount();
}
