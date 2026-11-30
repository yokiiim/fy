package com.fy.message.service;

import com.fy.message.entity.Message;
import com.fy.message.entity.MessageEvent;
import com.fy.message.mapper.MessageEventMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 消息行为事件：列表曝光、已读
 *
 * 唯一索引保证同一条消息同一事件只记一次，记录失败不影响消息主流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageEventService {

    private final MessageEventMapper messageEventMapper;

    public void recordExpose(Long userId, List<Message> messages) {
        if (messages == null) {
            return;
        }
        for (Message message : messages) {
            this.record(message.getId(), userId, MessageEvent.EXPOSE);
        }
    }

    public void recordRead(Long messageId, Long userId) {
        this.record(messageId, userId, MessageEvent.READ);
    }

    private void record(Long messageId, Long userId, String eventType) {
        if (messageId == null || userId == null) {
            return;
        }
        MessageEvent event = new MessageEvent();
        event.setMessageId(messageId);
        event.setUserId(userId);
        event.setEventType(eventType);
        try {
            this.messageEventMapper.insert(event);
        } catch (DuplicateKeyException e) {
            // 已记录过，忽略
        } catch (Exception e) {
            log.warn("[message-event] 记录失败 messageId={}, type={}, error={}",
                    messageId, eventType, e.getMessage());
        }
    }
}
