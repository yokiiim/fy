package com.fy.exam.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 考试提交结果
 */
@Data
public class ExamSubmitResult {

    /** 得分 */
    private BigDecimal score;

    /** 满分 */
    private BigDecimal totalScore;

    /** 答对题数 */
    private Integer correctCount;

    /** 总题数 */
    private Integer totalCount;

    /** 是否通过：0-否 1-是 */
    private Integer passed;
}
