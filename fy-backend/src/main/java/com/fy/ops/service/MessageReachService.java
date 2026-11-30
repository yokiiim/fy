package com.fy.ops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.ai.mapper.AiLearningPlanItemMapper;
import com.fy.message.entity.Message;
import com.fy.message.entity.MessageEvent;
import com.fy.message.entity.MessageReachDaily;
import com.fy.message.mapper.MessageEventMapper;
import com.fy.message.mapper.MessageMapper;
import com.fy.message.mapper.MessageReachDailyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 提醒触达日报
 *
 * 指标口径：
 * - sent：当天发出的「今日学习提醒」条数
 * - exposed：这些提醒在消息列表中被展示过的条数
 * - readCnt：这些提醒中已读的条数
 * - converted：收到提醒的用户里，提醒后 24 小时内完成过任一小节的人数
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageReachService {

    public static final String REMIND_TITLE = "今日学习提醒";

    private final MessageMapper messageMapper;
    private final MessageEventMapper messageEventMapper;
    private final MessageReachDailyMapper dailyMapper;
    private final AiLearningPlanItemMapper planItemMapper;

    /**
     * 重新计算指定日期并写入日报（重复执行结果幂等）
     */
    @Transactional(rollbackFor = Exception.class)
    public MessageReachDaily refresh(LocalDate date) {
        LocalDate day = date == null ? LocalDate.now() : date;
        LocalDateTime from = day.atStartOfDay();
        LocalDateTime to = day.plusDays(1).atStartOfDay();

        List<Message> reminders = this.messageMapper.selectList(new LambdaQueryWrapper<Message>()
                .eq(Message::getTitle, REMIND_TITLE)
                .ge(Message::getCreateTime, from)
                .lt(Message::getCreateTime, to));
        int sent = reminders.size();
        int read = (int) reminders.stream()
                .filter(m -> m.getIsRead() != null && m.getIsRead() == 1)
                .count();

        int exposed = 0;
        if (!reminders.isEmpty()) {
            List<Long> ids = reminders.stream().map(Message::getId).toList();
            Long count = this.messageEventMapper.selectCount(new LambdaQueryWrapper<MessageEvent>()
                    .eq(MessageEvent::getEventType, MessageEvent.EXPOSE)
                    .in(MessageEvent::getMessageId, ids));
            exposed = count == null ? 0 : count.intValue();
        }
        int converted = this.planItemMapper.countConvertedUsers(REMIND_TITLE, from, to);

        MessageReachDaily daily = new MessageReachDaily();
        daily.setStatDate(day);
        daily.setSent(sent);
        daily.setExposed(exposed);
        daily.setReadCnt(read);
        daily.setConverted(converted);
        if (this.dailyMapper.selectById(day) == null) {
            this.dailyMapper.insert(daily);
        } else {
            this.dailyMapper.updateById(daily);
        }
        log.info("[message-reach] date={}, sent={}, exposed={}, read={}, converted={}",
                day, sent, exposed, read, converted);
        return daily;
    }
}
