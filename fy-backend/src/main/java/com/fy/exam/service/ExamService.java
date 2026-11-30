package com.fy.exam.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.exam.dto.ExamSubmitResult;
import com.fy.exam.entity.ExamQuestion;
import com.fy.exam.entity.ExamRecord;
import com.fy.exam.mapper.ExamQuestionMapper;
import com.fy.exam.mapper.ExamRecordMapper;
import com.fy.learning.service.CertificateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

/**
 * 考试服务：抽题 + 判分
 */
@Slf4j
@Service
public class ExamService {

    @Autowired
    private ExamQuestionMapper questionMapper;

    @Autowired
    private ExamRecordMapper recordMapper;

    @Autowired
    private CertificateService certificateService;

    /**
     * 随机抽题（默认 10 道，不足则返回全部）
     * 返回前剥离 answer/analysis，避免答案经接口泄漏
     */
    public List<ExamQuestion> listQuestions(Long courseId, int count) {
        List<ExamQuestion> questions = questionMapper.selectList(new LambdaQueryWrapper<ExamQuestion>()
                .eq(ExamQuestion::getCourseId, courseId)
                .last("ORDER BY RAND() LIMIT " + count));
        questions.forEach(q -> {
            q.setAnswer(null);
            q.setAnalysis(null);
        });
        return questions;
    }

    /**
     * 提交答案并判分
     * answers 的 key 是题目 id，value 是用户答案
     */
    public ExamSubmitResult submit(Long courseId, Long userId, Map<Long, String> answers) {
        if (answers == null || answers.isEmpty()) {
            throw new BizException("答案不能为空");
        }

        List<ExamQuestion> questions = questionMapper.selectBatchIds(new ArrayList<>(answers.keySet()));
        if (questions.isEmpty()) {
            throw new BizException("题目不存在");
        }

        BigDecimal totalScore = BigDecimal.ZERO;   // 满分
        BigDecimal score = BigDecimal.ZERO;        // 得分
        int correct = 0;

        for (ExamQuestion q : questions) {
            int qScore = q.getScore() == null ? 0 : q.getScore();
            totalScore = totalScore.add(BigDecimal.valueOf(qScore));

            String userAns = answers.get(q.getId());
            if (userAns != null && isCorrect(q, userAns)) {
                score = score.add(BigDecimal.valueOf(qScore));
                correct++;
            }
        }

        // 及格线：得分 >= 满分 * 60%
        boolean passed = totalScore.compareTo(BigDecimal.ZERO) > 0
                && score.divide(totalScore, 2, RoundingMode.HALF_UP)
                        .compareTo(new BigDecimal("0.6")) >= 0;

        // 保存考试记录
        ExamRecord record = new ExamRecord();
        record.setCourseId(courseId);
        record.setUserId(userId);
        record.setScore(score);
        record.setPassed(passed ? 1 : 0);
        record.setAnswers(JSONUtil.toJsonStr(answers));
        record.setFinishTime(LocalDateTime.now());
        recordMapper.insert(record);

        // 及格后自动发放结业证书（发证接口本身幂等，重复考试不会产生多张）
        if (passed) {
            certificateService.issue(userId, courseId);
        }

        ExamSubmitResult result = new ExamSubmitResult();
        result.setScore(score);
        result.setTotalScore(totalScore);
        result.setCorrectCount(correct);
        result.setTotalCount(questions.size());
        result.setPassed(passed ? 1 : 0);
        return result;
    }

    /**
     * 判分：单选/判断精确匹配，多选忽略顺序比对，填空/问答主观题不自动判分
     */
    private boolean isCorrect(ExamQuestion q, String userAns) {
        int type = q.getType();
        if (type == 1 || type == 3) {
            return q.getAnswer() != null && q.getAnswer().trim().equalsIgnoreCase(userAns.trim());
        }
        if (type == 2) {
            return normalize(q.getAnswer()).equals(normalize(userAns));
        }
        return false;
    }

    /**
     * 查单条考试记录
     */
    public ExamRecord getRecord(Long recordId) {
        ExamRecord record = recordMapper.selectById(recordId);
        if (record == null) {
            throw new BizException("考试记录不存在");
        }
        return record;
    }

    /**
     * 查用户所有考试历史（按交卷时间倒序）
     */
    public List<ExamRecord> listRecordsByUser(Long userId) {
        return recordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getUserId, userId)
                .orderByDesc(ExamRecord::getFinishTime));
    }

    /**
     * 查用户某门课最近一次考试
     */
    public ExamRecord getLatestRecord(Long userId, Long courseId) {
        return recordMapper.selectOne(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getUserId, userId)
                .eq(ExamRecord::getCourseId, courseId)
                .orderByDesc(ExamRecord::getFinishTime)
                .last("LIMIT 1"));
    }

    /**
     * 规范化答案：去空格/逗号、转大写、排序，用于多选题比对
     */
    private String normalize(String s) {
        if (s == null) {
            return "";
        }
        char[] chars = s.replaceAll("[,，\\s]", "").toUpperCase().toCharArray();
        Arrays.sort(chars);
        return new String(chars);
    }
}
