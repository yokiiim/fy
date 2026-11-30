package com.fy.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.message.entity.Message;
import com.fy.message.mapper.MessageMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 站内消息服务：发送、列表、未读数、已读
 * 被评论回复、作业批改等业务联动调用 send() 生成通知
 */
@Service
public class MessageService {

    @Autowired
    private MessageMapper messageMapper;

    @Autowired
    private MessageEventService messageEventService;

    /**
     * 发送消息（fromUserId 传 null 表示系统发送）
     */
    public void send(Long fromUserId, Long toUserId, Integer type, String title, String content) {
        if (toUserId == null) {
            return;
        }
        Message message = new Message();
        message.setFromUserId(fromUserId == null ? 0L : fromUserId);
        message.setToUserId(toUserId);
        message.setType(type);
        message.setTitle(title);
        message.setContent(content);
        message.setIsRead(0);
        messageMapper.insert(message);
    }

    /**
     * 分页查询某用户的消息（按时间倒序）
     */
    public Page<Message> pageList(Long userId, int pageNum, int pageSize) {
        Page<Message> page = new Page<>(pageNum, pageSize);
        Page<Message> result = messageMapper.selectPage(page, new LambdaQueryWrapper<Message>()
                .eq(Message::getToUserId, userId)
                .orderByDesc(Message::getCreateTime));
        // 列表返回即视为曝光，用于提醒触达观测
        this.messageEventService.recordExpose(userId, result.getRecords());
        return result;
    }

    /**
     * 某用户未读消息数
     */
    public long unreadCount(Long userId) {
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<Message>()
                .eq(Message::getToUserId, userId)
                .eq(Message::getIsRead, 0));
        return count == null ? 0 : count;
    }

    /**
     * 标记某条消息已读（只能操作自己的消息）
     */
    public void read(Long id, Long userId) {
        Message message = messageMapper.selectById(id);
        if (message == null) {
            throw new BizException("消息不存在");
        }
        if (!message.getToUserId().equals(userId)) {
            throw new BizException("无权操作该消息");
        }
        if (message.getIsRead() != null && message.getIsRead() == 1) {
            this.messageEventService.recordRead(id, userId);
            return;
        }
        message.setIsRead(1);
        messageMapper.updateById(message);
        this.messageEventService.recordRead(id, userId);
    }

    /**
     * 全部标记已读
     */
    public void readAll(Long userId) {
        messageMapper.update(null, new LambdaUpdateWrapper<Message>()
                .eq(Message::getToUserId, userId)
                .eq(Message::getIsRead, 0)
                .set(Message::getIsRead, 1));
    }
}
