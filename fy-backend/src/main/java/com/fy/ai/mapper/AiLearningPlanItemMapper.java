package com.fy.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.ai.entity.AiLearningPlanItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

public interface AiLearningPlanItemMapper extends BaseMapper<AiLearningPlanItem> {

    /**
     * 触达转化：收到指定日期提醒的用户里，在提醒后 24 小时内完成过任一小节的人数
     */
    @Select("""
            SELECT COUNT(DISTINCT p.user_id)
            FROM message m
            JOIN ai_learning_plan p ON p.user_id = m.to_user_id
            JOIN ai_learning_plan_item i ON i.plan_id = p.id
            WHERE m.title = #{title}
              AND m.create_time >= #{from} AND m.create_time < #{to}
              AND i.finish_time >= m.create_time
              AND i.finish_time < DATE_ADD(m.create_time, INTERVAL 24 HOUR)
            """)
    int countConvertedUsers(@Param("title") String title,
                            @Param("from") LocalDateTime from,
                            @Param("to") LocalDateTime to);
}
