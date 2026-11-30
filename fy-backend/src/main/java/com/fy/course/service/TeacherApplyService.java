package com.fy.course.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.course.entity.CourseTeacher;
import com.fy.course.mapper.CourseTeacherMapper;
import com.fy.message.service.MessageService;
import com.fy.user.entity.User;
import com.fy.user.mapper.UserMapper;
import com.fy.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * 讲师入驻服务：学员申请 -> 运营审批 -> 通过后角色转为讲师
 * 复用 course_teacher 表，audit_status 作为审核状态
 */
@Service
public class TeacherApplyService {

    @Autowired
    private CourseTeacherMapper teacherMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private UserService userService;

    @Autowired
    private MessageService messageService;

    /**
     * 提交讲师申请（学员）
     */
    public void apply(Long userId, CourseTeacher apply) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        // 已有待审核/已通过的申请，不允许重复提交
        Long count = teacherMapper.selectCount(new LambdaQueryWrapper<CourseTeacher>()
                .eq(CourseTeacher::getUserId, userId)
                .in(CourseTeacher::getAuditStatus, 0, 1));
        if (count > 0) {
            throw new BizException("已有申请记录，请勿重复提交");
        }

        apply.setId(null);
        apply.setUserId(userId);
        apply.setAuditStatus(0);
        apply.setAvgScore(BigDecimal.valueOf(5.00));
        apply.setCourseCount(0);
        teacherMapper.insert(apply);
    }

    /**
     * 查自己的申请状态（学员）
     */
    public CourseTeacher getMyApply(Long userId) {
        return teacherMapper.selectOne(new LambdaQueryWrapper<CourseTeacher>()
                .eq(CourseTeacher::getUserId, userId)
                .orderByDesc(CourseTeacher::getId)
                .last("LIMIT 1"));
    }

    /**
     * 审批列表（运营，可按审核状态筛选）
     */
    public Page<CourseTeacher> pageApplies(int pageNum, int pageSize, Integer auditStatus) {
        Page<CourseTeacher> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<CourseTeacher> wrapper = new LambdaQueryWrapper<>();
        if (auditStatus != null) {
            wrapper.eq(CourseTeacher::getAuditStatus, auditStatus);
        }
        wrapper.orderByDesc(CourseTeacher::getId);
        return teacherMapper.selectPage(page, wrapper);
    }

    /**
     * 通过申请（运营）：审核通过 + 用户角色转为讲师(3)
     */
    @Transactional
    public void approve(Long applyId) {
        CourseTeacher teacher = teacherMapper.selectById(applyId);
        if (teacher == null) {
            throw new BizException("申请不存在");
        }
        if (teacher.getAuditStatus() != 0) {
            throw new BizException("该申请已处理");
        }
        teacher.setAuditStatus(1);
        teacherMapper.updateById(teacher);

        // 用户角色：学员 -> 讲师
        userService.setRole(teacher.getUserId(), 3);

        messageService.send(null, teacher.getUserId(), 1, "讲师申请已通过",
                "恭喜！你的讲师入驻申请已通过审核，现在可以发布课程并管理学员了。");
    }

    /**
     * 拒绝申请（运营）
     */
    public void reject(Long applyId, String reason) {
        CourseTeacher teacher = teacherMapper.selectById(applyId);
        if (teacher == null) {
            throw new BizException("申请不存在");
        }
        if (teacher.getAuditStatus() != 0) {
            throw new BizException("该申请已处理");
        }
        teacher.setAuditStatus(2);
        teacher.setRejectReason(reason);
        teacherMapper.updateById(teacher);

        messageService.send(null, teacher.getUserId(), 1, "讲师申请未通过",
                "很抱歉，你的讲师入驻申请未通过审核。"
                        + (reason == null || reason.isBlank() ? "" : "原因：" + reason));
    }
}
