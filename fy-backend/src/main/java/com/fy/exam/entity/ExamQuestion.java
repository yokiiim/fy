package com.fy.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 结业题库（对应 exam_question 表）
 */
@Data
@TableName("exam_question")
public class ExamQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属课程 ID */
    private Long courseId;

    /** 题型：1-单选 2-多选 3-判断 4-填空 5-问答 */
    private Integer type;

    /** 题干 */
    private String title;

    /** 选项 / 参考答案 */
    private String content;

    /** 正确答案 */
    private String answer;

    /** 分值 */
    private Integer score;

    /** 答案解析 */
    private String analysis;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
