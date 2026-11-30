package com.fy.ai.memory;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.fy.ai.config.ToolResultHolder;
import com.fy.ai.constants.Constant;
import org.springframework.ai.chat.messages.*;

import java.util.Map;

/**
 * 消息转换工具类，提供消息对象与 JSON 字符串之间的转换，主要用于 Redis 存储格式转换
 */
public class MessageUtil {

    /**
     * 将 Message 对象转换为 Redis 存储格式的 JSON 字符串
     */
    public static String toJson(Message message) {
        var myMessage = BeanUtil.toBean(message, MyMessage.class);
        myMessage.setTextContent(message.getText());
        if (message instanceof AssistantMessage assistantMessage) {
            myMessage.setToolCalls(assistantMessage.getToolCalls());

            // 停止生成时补存的消息没有 metadata.id，跳过工具结果关联即可
            var messageId = MapUtil.getStr(message.getMetadata(), Constant.ID);
            if (StrUtil.isNotBlank(messageId)) {
                var requestId = Convert.toStr(ToolResultHolder.get(messageId, Constant.REQUEST_ID));
                var params = ToolResultHolder.get(requestId);
                if (ObjectUtil.isNotEmpty(params)) {
                    myMessage.setParams(params);
                }
                ToolResultHolder.remove(messageId);
            }
        }

        if (message instanceof ToolResponseMessage toolResponseMessage) {
            myMessage.setToolResponses(toolResponseMessage.getResponses());
        }

        return JSONUtil.toJsonStr(myMessage);
    }

    /**
     * 将 Redis 存储的 JSON 字符串反序列化为对应的 Message 对象
     */
    public static Message toMessage(String json) {
        var myMessage = JSONUtil.toBean(json, MyMessage.class);
        var messageType = MessageType.valueOf(myMessage.getMessageType());
        switch (messageType) {
            case SYSTEM -> {
                return new SystemMessage(myMessage.getTextContent());
            }
            case USER -> {
                return UserMessage.builder()
                        .text(myMessage.getTextContent())
                        .metadata(myMessage.getMetadata())
                        .media(myMessage.getMedia())
                        .build();
            }
            case ASSISTANT -> {
                return new MyAssistantMessage(myMessage.getTextContent(), myMessage.getMetadata(),
                        myMessage.getToolCalls(), myMessage.getMedia(), myMessage.getParams());
            }
            case TOOL -> {
                return new ToolResponseMessage(myMessage.getToolResponses(), myMessage.getMetadata());
            }
        }

        throw new RuntimeException("Message data conversion failed.");
    }
}
