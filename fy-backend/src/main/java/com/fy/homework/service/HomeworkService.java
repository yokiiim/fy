package com.fy.homework.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.homework.entity.Homework;
import com.fy.homework.entity.HomeworkSubmission;
import com.fy.homework.mapper.HomeworkMapper;
import com.fy.homework.mapper.HomeworkSubmissionMapper;
import com.fy.message.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

/**
 * 作业服务：讲师布置、学员提交、讲师批改
 * 批改后给学员发站内消息（联动通知）
 */
@Service
public class HomeworkService {

    @Autowired
    private HomeworkMapper homeworkMapper;

    @Autowired
    private HomeworkSubmissionMapper submissionMapper;

    @Autowired
    private MessageService messageService;

    /**
     * 讲师布置作业（deadline 为字符串，格式 yyyy-MM-dd HH:mm:ss）
     */
    public void createHomework(Long courseId, String title, String content, String deadline) {
        if (title == null || title.trim().isEmpty()) {
            throw new BizException("作业标题不能为空");
        }
        Homework homework = new Homework();
        homework.setCourseId(courseId);
        homework.setTitle(title);
        homework.setContent(content);
        homework.setDeadline(parseDeadline(deadline));
        homeworkMapper.insert(homework);
    }

    /**
     * 某课程的作业列表（按时间倒序）
     */
    public List<Homework> listHomework(Long courseId) {
        return homeworkMapper.selectList(new LambdaQueryWrapper<Homework>()
                .eq(Homework::getCourseId, courseId)
                .orderByDesc(Homework::getCreateTime));
    }

    /**
     * 学员在某课程下的作业提交记录
     */
    public List<HomeworkSubmission> mySubmissions(Long courseId, Long userId) {
        List<Long> homeworkIds = listHomework(courseId).stream().map(Homework::getId).toList();
        if (homeworkIds.isEmpty()) {
            return Collections.emptyList();
        }
        return submissionMapper.selectList(new LambdaQueryWrapper<HomeworkSubmission>()
                .eq(HomeworkSubmission::getUserId, userId)
                .in(HomeworkSubmission::getHomeworkId, homeworkIds));
    }

    /**
     * 学员提交作业（已存在待批改记录则更新，否则新增）
     */
    public void submit(Long homeworkId, Long userId, String content) {
        if (content == null || content.trim().isEmpty()) {
            throw new BizException("作业内容不能为空");
        }
        HomeworkSubmission submission = submissionMapper.selectOne(
                new LambdaQueryWrapper<HomeworkSubmission>()
                        .eq(HomeworkSubmission::getHomeworkId, homeworkId)
                        .eq(HomeworkSubmission::getUserId, userId));

        if (submission == null) {
            submission = new HomeworkSubmission();
            submission.setHomeworkId(homeworkId);
            submission.setUserId(userId);
            submission.setContent(content);
            submission.setStatus(0);
            submission.setSubmitTime(LocalDateTime.now());
            submissionMapper.insert(submission);
        } else {
            submission.setContent(content);
            submission.setStatus(0);
            submission.setScore(null);
            submission.setComment(null);
            submission.setReviewTime(null);
            submission.setSubmitTime(LocalDateTime.now());
            submissionMapper.updateById(submission);
        }
    }

    /**
     * 某作业的所有提交记录
     */
    public List<HomeworkSubmission> listSubmissions(Long homeworkId) {
        return submissionMapper.selectList(new LambdaQueryWrapper<HomeworkSubmission>()
                .eq(HomeworkSubmission::getHomeworkId, homeworkId)
                .orderByDesc(HomeworkSubmission::getSubmitTime));
    }

    /**
     * 查询作业所属课程 ID（供讲师归属校验使用）
     */
    public Long courseIdOfHomework(Long homeworkId) {
        Homework homework = homeworkMapper.selectById(homeworkId);
        if (homework == null) {
            throw new BizException("作业不存在");
        }
        return homework.getCourseId();
    }

    /**
     * 查询提交记录所属课程 ID（供讲师归属校验使用）
     */
    public Long courseIdOfSubmission(Long submissionId) {
        HomeworkSubmission submission = submissionMapper.selectById(submissionId);
        if (submission == null) {
            throw new BizException("提交记录不存在");
        }
        Homework homework = homeworkMapper.selectById(submission.getHomeworkId());
        if (homework == null) {
            throw new BizException("作业不存在");
        }
        return homework.getCourseId();
    }

    /**
     * 讲师批改作业，批改后给学员发消息
     */
    public void review(Long submissionId, BigDecimal score, String comment) {
        HomeworkSubmission submission = submissionMapper.selectById(submissionId);
        if (submission == null) {
            throw new BizException("提交记录不存在");
        }
        submission.setScore(score);
        submission.setComment(comment);
        submission.setStatus(1);
        submission.setReviewTime(LocalDateTime.now());
        submissionMapper.updateById(submission);

        // 联动通知：给学员发「作业批改」消息
        messageService.send(null, submission.getUserId(), 3,
                "作业已批改", "你的作业得分：" + score + "，评语：" + comment);
    }

    /**
     * 解析截止时间字符串
     */
    private LocalDateTime parseDeadline(String deadline) {
        if (deadline == null || deadline.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(deadline.trim(),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            throw new BizException("截止时间格式错误，应为 yyyy-MM-dd HH:mm:ss");
        }
    }
}
