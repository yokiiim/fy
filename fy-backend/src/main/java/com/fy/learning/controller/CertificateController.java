package com.fy.learning.controller;

import com.fy.common.context.UserContext;
import com.fy.common.result.Result;
import com.fy.learning.entity.CourseCertificate;
import com.fy.learning.service.CertificateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 结业证书接口（路径 /api/learning/**）
 * 持证人统一取自 JWT。
 */
@RestController
@RequestMapping("/api/learning")
public class CertificateController {

    @Autowired
    private CertificateService certificateService;

    /**
     * 发证（考试及格后调用）
     * POST /api/learning/certificate?courseId=1
     */
    @PostMapping("/certificate")
    public Result<CourseCertificate> issue(@RequestParam Long courseId) {
        return Result.success(certificateService.issue(UserContext.requireUserId(), courseId));
    }

    /**
     * 我的证书列表
     * GET /api/learning/certificates
     */
    @GetMapping("/certificates")
    public Result<List<CourseCertificate>> myCertificates() {
        return Result.success(certificateService.myCertificates(UserContext.requireUserId()));
    }

    /**
     * 证书详情
     * GET /api/learning/certificate/1
     */
    @GetMapping("/certificate/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.success(certificateService.detail(id));
    }
}
