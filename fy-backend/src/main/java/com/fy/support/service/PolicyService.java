package com.fy.support.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fy.common.exception.BizException;
import com.fy.support.entity.PlatformPolicy;
import com.fy.support.enums.PolicyScene;
import com.fy.support.mapper.PlatformPolicyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 平台规则匹配
 *
 * 退款、发票这类问题不允许模型自由生成，必须命中规则后返回固定话术。
 * 规则缓存在进程内，60 秒自动失效，避免每次对话都查库。
 * 每次命中会累加 hit_count 与最后命中时间，便于运营判断规则是否有效。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyService {

    private static final long CACHE_TTL_MS = 60_000L;

    private static final String SCOPE_ALL = "ALL";

    private static final Set<String> SCOPES = Set.of(SCOPE_ALL, "CHAT", "TICKET");

    private final PlatformPolicyMapper policyMapper;

    private volatile List<PlatformPolicy> cache = List.of();
    private volatile long loadedAt = 0L;

    /**
     * 关键词匹配：先按生效范围过滤，再按优先级降序，同一规则内取最长的命中词
     */
    public Optional<PolicyMatch> match(String question, PolicyScene scene) {
        if (question == null || question.isBlank()) {
            return Optional.empty();
        }
        String text = question.toLowerCase(Locale.ROOT);
        for (PlatformPolicy policy : this.policies()) {
            if (!this.appliesTo(policy, scene)) {
                continue;
            }
            if (this.containsAny(text, policy.getExcludeKeywords())) {
                continue;
            }
            String keyword = this.longestHit(text, policy.getKeywords());
            if (keyword != null) {
                this.countHit(policy);
                return Optional.of(new PolicyMatch(policy, keyword));
            }
        }
        return Optional.empty();
    }

    /**
     * 未命中规则时归为 OTHER
     */
    public String categoryOf(String question) {
        return this.match(question, PolicyScene.TICKET)
                .map(match -> match.policy().getCategory())
                .orElse("OTHER");
    }

    /**
     * 运营预览：只计算命中结果，不累加命中统计
     *
     * 与 match 使用同一套排序与过滤逻辑，避免「预览命中、线上不命中」。
     */
    public PolicyPreview preview(String question, PolicyScene scene) {
        if (question == null || question.isBlank()) {
            return new PolicyPreview("", scene.name(), null, List.of());
        }
        String text = question.toLowerCase(Locale.ROOT);
        List<PreviewItem> items = new ArrayList<>();
        PreviewItem winner = null;
        for (PlatformPolicy policy : this.policies()) {
            String keyword = this.longestHit(text, policy.getKeywords());
            if (keyword == null) {
                continue;
            }
            String reason = null;
            if (!this.appliesTo(policy, scene)) {
                reason = "SCOPE_MISMATCH";
            } else if (this.containsAny(text, policy.getExcludeKeywords())) {
                reason = "EXCLUDED";
            } else if (winner != null) {
                reason = "LOWER_PRIORITY";
            }
            PreviewItem item = new PreviewItem(policy.getCode(), policy.getTitle(),
                    policy.getCategory(), policy.getScope(), policy.getPriority(),
                    keyword, reason == null, reason);
            if (reason == null) {
                winner = item;
            }
            items.add(item);
        }
        return new PolicyPreview(question, scene.name(), winner, items);
    }

    /**
     * 客服工作台按编号/标题/关键词查启用规则
     */
    public List<PlatformPolicy> list(String keyword) {
        var wrapper = Wrappers.<PlatformPolicy>lambdaQuery()
                .eq(PlatformPolicy::getStatus, 1)
                .orderByDesc(PlatformPolicy::getPriority)
                .orderByAsc(PlatformPolicy::getCode);
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.and(w -> w.like(PlatformPolicy::getCode, keyword)
                    .or().like(PlatformPolicy::getTitle, keyword)
                    .or().like(PlatformPolicy::getKeywords, keyword));
        }
        return this.policyMapper.selectList(wrapper);
    }

    // ---------------------------------------------------------------- 运营配置

    /**
     * 运营端分页：可含停用规则，按优先级 → 命中次数 → 编号排序
     */
    public Page<PlatformPolicy> adminPage(int pageNum, int pageSize, String keyword,
                                          String scope, Integer status) {
        var wrapper = Wrappers.<PlatformPolicy>lambdaQuery();
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.and(w -> w.like(PlatformPolicy::getCode, keyword)
                    .or().like(PlatformPolicy::getTitle, keyword)
                    .or().like(PlatformPolicy::getKeywords, keyword));
        }
        if (StrUtil.isNotBlank(scope)) {
            wrapper.eq(PlatformPolicy::getScope, scope);
        }
        if (status != null) {
            wrapper.eq(PlatformPolicy::getStatus, status);
        }
        wrapper.orderByDesc(PlatformPolicy::getPriority)
                .orderByDesc(PlatformPolicy::getHitCount)
                .orderByAsc(PlatformPolicy::getCode);
        return this.policyMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
    }

    public PlatformPolicy create(PlatformPolicy policy) {
        this.normalize(policy);
        Long exists = this.policyMapper.selectCount(Wrappers.<PlatformPolicy>lambdaQuery()
                .eq(PlatformPolicy::getCode, policy.getCode()));
        if (exists != null && exists > 0) {
            throw new BizException(400, "规则编号已存在：" + policy.getCode());
        }
        policy.setId(null);
        policy.setVersion(1);
        policy.setHitCount(0);
        policy.setLastHitAt(null);
        this.policyMapper.insert(policy);
        this.refresh();
        return policy;
    }

    public PlatformPolicy update(Long id, PlatformPolicy input) {
        PlatformPolicy existing = this.policyMapper.selectById(id);
        if (existing == null) {
            throw new BizException(404, "规则不存在");
        }
        this.normalize(input);
        Long duplicated = this.policyMapper.selectCount(Wrappers.<PlatformPolicy>lambdaQuery()
                .eq(PlatformPolicy::getCode, input.getCode())
                .ne(PlatformPolicy::getId, id));
        if (duplicated != null && duplicated > 0) {
            throw new BizException(400, "规则编号已存在：" + input.getCode());
        }
        // 命中统计与创建时间不随编辑变化，版本号 +1 留痕
        input.setId(id);
        input.setHitCount(existing.getHitCount());
        input.setLastHitAt(existing.getLastHitAt());
        input.setVersion((existing.getVersion() == null ? 1 : existing.getVersion()) + 1);
        input.setCreateTime(existing.getCreateTime());
        this.policyMapper.updateById(input);
        this.refresh();
        return input;
    }

    public void setStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "status 只能是 0（停用）或 1（启用）");
        }
        PlatformPolicy existing = this.policyMapper.selectById(id);
        if (existing == null) {
            throw new BizException(404, "规则不存在");
        }
        this.policyMapper.update(null, Wrappers.<PlatformPolicy>lambdaUpdate()
                .eq(PlatformPolicy::getId, id)
                .set(PlatformPolicy::getStatus, status));
        this.refresh();
    }

    /**
     * 规则变更后调用，或等缓存自然过期
     */
    public void refresh() {
        this.loadedAt = 0L;
    }

    private void normalize(PlatformPolicy policy) {
        if (policy == null) {
            throw new BizException(400, "规则内容不能为空");
        }
        policy.setCode(StrUtil.trim(policy.getCode()));
        policy.setCategory(StrUtil.isBlank(policy.getCategory())
                ? null : policy.getCategory().trim().toUpperCase(Locale.ROOT));
        policy.setTitle(StrUtil.trim(policy.getTitle()));
        policy.setKeywords(StrUtil.trim(policy.getKeywords()));
        policy.setExcludeKeywords(StrUtil.trim(policy.getExcludeKeywords()));
        policy.setAnswer(StrUtil.trim(policy.getAnswer()));
        policy.setScope(StrUtil.isBlank(policy.getScope())
                ? SCOPE_ALL : policy.getScope().trim().toUpperCase(Locale.ROOT));

        if (StrUtil.isBlank(policy.getCode())) {
            throw new BizException(400, "规则编号不能为空");
        }
        if (StrUtil.isBlank(policy.getCategory())) {
            throw new BizException(400, "规则分类不能为空");
        }
        if (StrUtil.isBlank(policy.getTitle())) {
            throw new BizException(400, "规则标题不能为空");
        }
        if (StrUtil.isBlank(policy.getKeywords())) {
            throw new BizException(400, "关键词不能为空");
        }
        if (StrUtil.isBlank(policy.getAnswer())) {
            throw new BizException(400, "固定话术不能为空");
        }
        if (!SCOPES.contains(policy.getScope())) {
            throw new BizException(400, "生效范围只能是 ALL / CHAT / TICKET");
        }
        if (policy.getPriority() == null) {
            policy.setPriority(0);
        }
        if (policy.getStatus() == null) {
            policy.setStatus(1);
        }
        if (policy.getStatus() != 0 && policy.getStatus() != 1) {
            throw new BizException(400, "状态只能是 0（停用）或 1（启用）");
        }
    }

    private List<PlatformPolicy> policies() {
        long now = System.currentTimeMillis();
        if (now - this.loadedAt > CACHE_TTL_MS) {
            List<PlatformPolicy> list = this.policyMapper.selectList(
                    Wrappers.<PlatformPolicy>lambdaQuery()
                            .eq(PlatformPolicy::getStatus, 1)
                            .orderByDesc(PlatformPolicy::getPriority));
            list.sort(Comparator.comparingInt((PlatformPolicy p) -> -p.getPriority())
                    .thenComparingInt(p -> -this.maxKeywordLength(p.getKeywords())));
            this.cache = list;
            this.loadedAt = now;
            log.info("[policy] 规则缓存刷新, size={}", list.size());
        }
        return this.cache;
    }

    /**
     * 命中统计：先写库，再同步缓存里的对象，保证运营页面数据即时可读
     */
    private void countHit(PlatformPolicy policy) {
        LocalDateTime now = LocalDateTime.now();
        try {
            this.policyMapper.update(null, Wrappers.<PlatformPolicy>lambdaUpdate()
                    .eq(PlatformPolicy::getId, policy.getId())
                    .setSql("hit_count = hit_count + 1")
                    .set(PlatformPolicy::getLastHitAt, now));
            policy.setHitCount((policy.getHitCount() == null ? 0 : policy.getHitCount()) + 1);
            policy.setLastHitAt(now);
        } catch (Exception e) {
            // 统计失败不影响用户拿到固定话术
            log.warn("[policy] 命中统计写入失败 code={}", policy.getCode(), e);
        }
    }

    private boolean appliesTo(PlatformPolicy policy, PolicyScene scene) {
        if (scene == null || StrUtil.isBlank(policy.getScope()) || SCOPE_ALL.equalsIgnoreCase(policy.getScope())) {
            return true;
        }
        return scene.name().equalsIgnoreCase(policy.getScope());
    }

    private boolean containsAny(String text, String keywords) {
        for (String word : this.split(keywords)) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private String longestHit(String text, String keywords) {
        String hit = null;
        for (String word : this.split(keywords)) {
            if (text.contains(word) && (hit == null || word.length() > hit.length())) {
                hit = word;
            }
        }
        return hit;
    }

    private List<String> split(String keywords) {
        List<String> list = new ArrayList<>();
        if (keywords == null) {
            return list;
        }
        for (String raw : keywords.split("[,，]")) {
            String word = raw.trim().toLowerCase(Locale.ROOT);
            if (!word.isEmpty()) {
                list.add(word);
            }
        }
        return list;
    }

    private int maxKeywordLength(String keywords) {
        int max = 0;
        for (String word : this.split(keywords)) {
            max = Math.max(max, word.length());
        }
        return max;
    }

    /**
     * @param policy  命中的规则
     * @param keyword 命中的关键词，便于排查「为什么这条问题被固定返回」
     */
    public record PolicyMatch(PlatformPolicy policy, String keyword) {
    }

    /**
     * @param selected 是否为最终生效规则（场景、排除词、优先级都通过）
     * @param reason   未生效原因：SCOPE_MISMATCH / EXCLUDED / LOWER_PRIORITY
     */
    public record PreviewItem(String code, String title, String category, String scope,
                              Integer priority, String keyword, boolean selected, String reason) {
    }

    public record PolicyPreview(String question, String scene, PreviewItem winner, List<PreviewItem> items) {
    }
}
