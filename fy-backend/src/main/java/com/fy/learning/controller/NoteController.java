package com.fy.learning.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.learning.entity.CourseNote;
import com.fy.learning.service.NoteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 课程笔记接口（路径 /api/learning/**）
 * 笔记归属人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/learning")
public class NoteController {

    @Autowired
    private NoteService noteService;

    /**
     * 添加笔记
     * POST /api/learning/note
     * body: {"courseId":1,"sectionId":11,"content":"这是我的笔记"}
     */
    @PostMapping("/note")
    public Result<Void> add(@RequestBody Map<String, Object> body) {
        Long courseId = body.get("courseId") == null ? null : ((Number) body.get("courseId")).longValue();
        Long sectionId = body.get("sectionId") == null ? null : ((Number) body.get("sectionId")).longValue();
        String content = (String) body.get("content");
        noteService.add(UserContext.requireUserId(), courseId, sectionId, content);
        return Result.success();
    }

    /**
     * 我的笔记（可按课程过滤）
     * GET /api/learning/notes?courseId=1
     */
    @GetMapping("/notes")
    public Result<List<CourseNote>> list(@RequestParam(required = false) Long courseId) {
        return Result.success(noteService.list(UserContext.requireUserId(), courseId));
    }

    /**
     * 删除笔记
     * DELETE /api/learning/note/1
     */
    @DeleteMapping("/note/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        noteService.delete(id, UserContext.requireUserId());
        return Result.success();
    }
}
