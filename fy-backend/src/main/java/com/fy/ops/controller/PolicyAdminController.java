package com.fy.ops.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.hutool.core.util.StrUtil;
import com.fy.common.exception.BizException;
import com.fy.common.result.Result;
import com.fy.support.entity.PlatformPolicy;
import com.fy.support.enums.PolicyScene;
import com.fy.support.service.PolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 规则库运营配置
 *
 * /api/ops/** 由 AdminInterceptor 限制为运营(1)与超管(0)。
 * 命中统计由 PolicyService 在每次命中时累加，本控制器只负责读取与配置。
 */
@RestController
@RequestMapping("/api/ops/policies")
@RequiredArgsConstructor
public class PolicyAdminController {

    private final PolicyService policyService;

    /**
     * 规则分页：可按编号/标题/关键词、生效范围、启停状态筛选
     * GET /api/ops/policies?pageNum=1&pageSize=10&scope=ALL&status=1&keyword=退款
     */
    @GetMapping
    public Result<Page<PlatformPolicy>> page(@RequestParam(defaultValue = "1") int pageNum,
                                            @RequestParam(defaultValue = "10") int pageSize,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String scope,
                                            @RequestParam(required = false) Integer status) {
        return Result.success(this.policyService.adminPage(pageNum, pageSize, keyword, scope, status));
    }

    public record PreviewRequest(String question, String scene) {
    }

    /**
     * 命中预览：输入一句话返回命中的规则与落选原因，不写命中统计
     * POST /api/ops/policies/preview
     * body: {"question":"课程能退款吗","scene":"CHAT"}
     */
    @PostMapping("/preview")
    public Result<PolicyService.PolicyPreview> preview(@RequestBody PreviewRequest request) {
        if (StrUtil.isBlank(request.question())) {
            throw new BizException(400, "请输入要预览的问题");
        }
        PolicyScene scene = "TICKET".equalsIgnoreCase(request.scene())
                ? PolicyScene.TICKET : PolicyScene.CHAT;
        return Result.success(this.policyService.preview(request.question().trim(), scene));
    }

    /**
     * 新增规则
     * POST /api/ops/policies
     */
    @PostMapping
    public Result<PlatformPolicy> create(@RequestBody PlatformPolicy policy) {
        return Result.success(this.policyService.create(policy));
    }

    /**
     * 编辑规则（版本号自动 +1，命中统计保持不变）
     * PUT /api/ops/policies/1
     */
    @PutMapping("/{id}")
    public Result<PlatformPolicy> update(@PathVariable Long id, @RequestBody PlatformPolicy policy) {
        return Result.success(this.policyService.update(id, policy));
    }

    /**
     * 启用/停用规则（status: 0-停用 1-启用）
     * POST /api/ops/policies/1/status?status=0
     */
    @PostMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        this.policyService.setStatus(id, status);
        return Result.success();
    }
}
