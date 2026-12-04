package com.lautung.lingshu.oa.security.authz;

import org.springframework.util.StringUtils;

/**
 * 后台方法级门禁判定端口（由 {@code lingshu-oa-auth} 的 {@code BackofficeGate} 实现）。
 *
 * <p>为什么放 {@code security}：8 个业务域模块都依赖 {@code security} 但不（或不应）反向依赖
 * {@code auth}，切面按接口委派判定即可保持既有模块 DAG 无环。
 */
public interface BackofficeAccessChecker {

    /** 读端点：页面授予覆盖读。 */
    boolean isAllowed(String pagePath);

    /** 写端点：页面授予 + 单个按钮权限标识。 */
    boolean isAllowed(String pagePath, String permission);

    /** 写端点（OR 语义）：页面授予 + 满足任意一个非空按钮权限标识。 */
    default boolean isAllowedAny(String pagePath, String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return isAllowed(pagePath);
        }
        boolean hasAnyNonBlank = false;
        for (String permission : permissions) {
            if (!StringUtils.hasText(permission)) {
                continue;
            }
            hasAnyNonBlank = true;
            if (isAllowed(pagePath, permission)) {
                return true;
            }
        }
        return !hasAnyNonBlank && isAllowed(pagePath);
    }
}
