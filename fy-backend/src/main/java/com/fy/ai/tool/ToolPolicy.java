package com.fy.ai.tool;

import com.fy.ai.enums.IdemScope;

/**
 * 工具执行策略：由 @AgentTool 注解解析得到
 */
public record ToolPolicy(String name,
                         boolean readOnly,
                         boolean idempotent,
                         IdemScope idemScope,
                         boolean requireConfirm,
                         String confirmText,
                         int[] requiredRoles,
                         long timeoutMs,
                         int maxResultChars,
                         boolean audit) {

    /**
     * 角色校验：未配置角色表示不限制；超管(0)始终放行
     */
    public boolean allows(Integer role) {
        if (requiredRoles == null || requiredRoles.length == 0) {
            return true;
        }
        if (role == null) {
            return false;
        }
        if (role == 0) {
            return true;
        }
        for (int required : requiredRoles) {
            if (required == role) {
                return true;
            }
        }
        return false;
    }
}
