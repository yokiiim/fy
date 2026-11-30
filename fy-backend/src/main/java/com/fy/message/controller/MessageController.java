package com.fy.message.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.message.entity.Message;
import com.fy.message.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 站内消息接口（路径 /api/message/**）
 * 消息归属人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/message")
public class MessageController {

    @Autowired
    private MessageService messageService;

    /**
     * 当前用户的消息列表
     * GET /api/message/list?pageNum=1&pageSize=10
     */
    @GetMapping("/list")
    public Result<Page<Message>> list(@RequestParam(defaultValue = "1") int pageNum,
                                      @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(messageService.pageList(UserContext.requireUserId(), pageNum, pageSize));
    }

    /**
     * 未读消息数
     * GET /api/message/unread-count
     */
    @GetMapping("/unread-count")
    public Result<Long> unreadCount() {
        return Result.success(messageService.unreadCount(UserContext.requireUserId()));
    }

    /**
     * 标记已读（只能标记自己的消息）
     * POST /api/message/read/1
     */
    @PostMapping("/read/{id}")
    public Result<Void> read(@PathVariable Long id) {
        messageService.read(id, UserContext.requireUserId());
        return Result.success();
    }

    /**
     * 全部已读
     * POST /api/message/read-all
     */
    @PostMapping("/read-all")
    public Result<Void> readAll() {
        messageService.readAll(UserContext.requireUserId());
        return Result.success();
    }

    /**
     * 发送消息（手动发送/私信）
     * POST /api/message/send
     * body: {"fromUserId":1,"toUserId":2,"type":4,"title":"你好","content":"私信内容"}
     */
    @PostMapping("/send")
    public Result<Void> send(@RequestBody Map<String, Object> body) {
        Long fromUserId = body.get("fromUserId") == null ? null
                : ((Number) body.get("fromUserId")).longValue();
        Long toUserId = ((Number) body.get("toUserId")).longValue();
        Integer type = ((Number) body.get("type")).intValue();
        String title = (String) body.get("title");
        String content = (String) body.get("content");
        messageService.send(fromUserId, toUserId, type, title, content);
        return Result.success();
    }
}
