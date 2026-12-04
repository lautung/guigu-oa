package com.lautung.lingshu.oa.auth.service;

import com.lautung.lingshu.oa.auth.grant.BackofficeGrant;
import com.lautung.lingshu.oa.security.authz.BackofficeAccessChecker;
import com.lautung.lingshu.oa.security.custom.LoginUserInfoHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 后台的唯一方法级 gate（ADR 0056 / #348）：读端点只判页面授予，写端点再判按钮点。
 * 判定顺序页面先、按钮后；拒绝统一由 {@code AccessDeniedException} 或
 * {@code BackofficeAccessDeniedException} 收成 HTTP 200 + code 205。
 */
@Component("backofficeGate")
public class BackofficeGate implements BackofficeAccessChecker {

    private final BackofficeGrant backofficeGrant;

    public BackofficeGate(BackofficeGrant backofficeGrant) {
        this.backofficeGrant = backofficeGrant;
    }

    /** 读端点：页面授予覆盖读。 */
    @Override
    public boolean isAllowed(String pagePath) {
        return isAllowedAny(pagePath);
    }

    /** 写端点：页面授予 + 按钮点。 */
    @Override
    public boolean isAllowed(String pagePath, String permission) {
        return StringUtils.hasText(permission)
                ? isAllowedAny(pagePath, permission)
                : isAllowedAny(pagePath);
    }

    /** 写端点（OR 语义）：页面授予 + 满足任意一个非空按钮点。 */
    @Override
    public boolean isAllowedAny(String pagePath, String... permissions) {
        Long userId = LoginUserInfoHelper.getUserId();
        if (userId == null) {
            return false;
        }
        BackofficeGrant.Snapshot snapshot = backofficeGrant.snapshot(userId);
        if (!snapshot.covers(pagePath)) {
            return false;
        }
        if (permissions == null || permissions.length == 0) {
            return true;
        }
        boolean hasAnyNonBlank = false;
        for (String permission : permissions) {
            if (!StringUtils.hasText(permission)) {
                continue;
            }
            hasAnyNonBlank = true;
            if (snapshot.permissions().contains(permission)) {
                return true;
            }
        }
        return !hasAnyNonBlank;
    }
}
