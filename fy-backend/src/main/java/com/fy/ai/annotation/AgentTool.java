package com.fy.ai.annotation;

import com.fy.ai.enums.IdemScope;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 受治理的 Agent 工具声明
 *
 * 只标注在 @Tool 方法上，由 AgentToolRegistrar 包装成带守卫的 ToolCallback：
 * 身份校验 → 角色校验 → 幂等 → 超时 → 审计 → 结果裁剪
 *
 * 注意：name 必须与 @Tool 生效的工具名一致（默认等于方法名）
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AgentTool {

    /** 工具名，默认取方法名 */
    String name() default "";

    /** 是否只读：只读工具不会产生副作用 */
    boolean readOnly() default true;

    /** 是否幂等：写操作必须开启，同一幂等键只执行一次 */
    boolean idempotent() default false;

    /**
     * 幂等作用域
     * SESSION：只在同一会话内去重（默认）
     * BUSINESS：跨会话去重，适用于下单这类一次性交易；时间窗口由 fy.ai.tool.business-idem-window-seconds 控制
     */
    IdemScope idemScope() default IdemScope.SESSION;

    /** 是否需要用户二次确认（写操作建议开启，由上层流程保证） */
    boolean requireConfirm() default false;

    /** 二次确认时展示给用户的文案，为空则使用默认文案 */
    String confirmText() default "";

    /** 允许调用该工具的角色，空表示不限制；0=超管 1=运营 2=学员 3=讲师 */
    int[] requiredRoles() default {};

    /** 单次执行超时（毫秒），0 表示使用全局默认值 */
    long timeoutMs() default 0;

    /** 回传给模型的最大字符数，0 表示使用全局默认值 */
    int maxResultChars() default 0;

    /** 是否记录调用审计 */
    boolean audit() default true;
}
