package com.fy.support.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客服快捷话术（service_quick_reply）
 */
@Data
@TableName("service_quick_reply")
public class ServiceQuickReply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String category;

    private String title;

    private String content;

    private Integer useCount;

    private Integer enabled;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
