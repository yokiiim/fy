package com.fy.learning.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.learning.entity.CourseNote;
import com.fy.learning.mapper.CourseNoteMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 课程笔记服务
 */
@Service
public class NoteService {

    @Autowired
    private CourseNoteMapper noteMapper;

    /**
     * 添加笔记
     */
    public void add(Long userId, Long courseId, Long sectionId, String content) {
        if (content == null || content.trim().isEmpty()) {
            throw new BizException("笔记内容不能为空");
        }
        CourseNote note = new CourseNote();
        note.setUserId(userId);
        note.setCourseId(courseId);
        note.setSectionId(sectionId);
        note.setContent(content);
        noteMapper.insert(note);
    }

    /**
     * 我的笔记（可按课程过滤）
     */
    public List<CourseNote> list(Long userId, Long courseId) {
        return noteMapper.selectList(new LambdaQueryWrapper<CourseNote>()
                .eq(CourseNote::getUserId, userId)
                .eq(courseId != null, CourseNote::getCourseId, courseId)
                .orderByDesc(CourseNote::getId));
    }

    /**
     * 删除笔记（只能删自己的）
     */
    public void delete(Long noteId, Long userId) {
        CourseNote note = noteMapper.selectById(noteId);
        if (note == null || !note.getUserId().equals(userId)) {
            throw new BizException("笔记不存在或无权删除");
        }
        noteMapper.deleteById(noteId);
    }
}
