package com.fy.learning.service;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.course.entity.Course;
import com.fy.course.mapper.CourseMapper;
import com.fy.exam.entity.ExamRecord;
import com.fy.exam.mapper.ExamRecordMapper;
import com.fy.learning.entity.CourseCertificate;
import com.fy.learning.mapper.CourseCertificateMapper;
import com.fy.user.entity.User;
import com.fy.user.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 结业证书服务：考试及格后发证
 */
@Service
public class CertificateService {

    @Autowired
    private CourseCertificateMapper certMapper;

    @Autowired
    private ExamRecordMapper examRecordMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private UserMapper userMapper;

    /**
     * 发证（校验已通过考试，防重复，取最高分）
     */
    public CourseCertificate issue(Long userId, Long courseId) {
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BizException("课程不存在");
        }

        List<ExamRecord> passedRecords = examRecordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getUserId, userId)
                .eq(ExamRecord::getCourseId, courseId)
                .eq(ExamRecord::getPassed, 1));
        if (passedRecords.isEmpty()) {
            throw new BizException("尚未通过考试，无法发证");
        }

        // 快速路径：已发过证书直接返回，避免重复请求走到插入
        CourseCertificate existing = this.findByUserAndCourse(userId, courseId);
        if (existing != null) {
            return existing;
        }

        BigDecimal maxScore = passedRecords.stream()
                .map(ExamRecord::getScore)
                .filter(Objects::nonNull)
                .max(BigDecimal::compareTo)
                .orElse(null);

        CourseCertificate cert = new CourseCertificate();
        cert.setUserId(userId);
        cert.setCourseId(courseId);
        cert.setCertNo("CERT" + IdUtil.getSnowflakeNextId());
        cert.setScore(maxScore);
        cert.setIssueTime(LocalDateTime.now());

        try {
            certMapper.insert(cert);
            return cert;
        } catch (DuplicateKeyException e) {
            // 并发下另一个请求已先插入：回查并返回同一张证书，保证接口幂等
            CourseCertificate concurrent = this.findByUserAndCourse(userId, courseId);
            if (concurrent != null) {
                return concurrent;
            }
            throw e;
        }
    }

    private CourseCertificate findByUserAndCourse(Long userId, Long courseId) {
        return certMapper.selectOne(new LambdaQueryWrapper<CourseCertificate>()
                .eq(CourseCertificate::getUserId, userId)
                .eq(CourseCertificate::getCourseId, courseId));
    }

    /**
     * 我的证书列表
     */
    public List<CourseCertificate> myCertificates(Long userId) {
        return certMapper.selectList(new LambdaQueryWrapper<CourseCertificate>()
                .eq(CourseCertificate::getUserId, userId)
                .orderByDesc(CourseCertificate::getIssueTime));
    }

    /**
     * 证书详情（含课程名、证书名称/说明、学员昵称）
     */
    public Map<String, Object> detail(Long certId) {
        CourseCertificate cert = certMapper.selectById(certId);
        if (cert == null) {
            throw new BizException("证书不存在");
        }
        Course course = courseMapper.selectById(cert.getCourseId());
        User user = userMapper.selectById(cert.getUserId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("certNo", cert.getCertNo());
        result.put("score", cert.getScore());
        result.put("issueTime", cert.getIssueTime());
        result.put("courseName", course == null ? null : course.getName());
        result.put("certName", course == null ? null : course.getCertName());
        result.put("certDesc", course == null ? null : course.getCertDesc());
        result.put("userName", user == null ? null : user.getNickname());
        return result;
    }
}
