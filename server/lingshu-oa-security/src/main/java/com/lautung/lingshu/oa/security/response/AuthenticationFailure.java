package com.lautung.lingshu.oa.security.response;

import com.lautung.lingshu.oa.common.result.AuthFailureSemantics;
import com.lautung.lingshu.oa.common.result.ResultCodeEnum;

/**
 * 认证家族失败（HTTP 401 + 业务码；ADR 0037/0079）：
 * 涵盖凭证无效/过期/顶号/强退（208）与账号停用/临时封禁（209）。
 */
public enum AuthenticationFailure {
    INVALID_TOKEN(AuthFailureSemantics.INVALID_TOKEN),
    TOKEN_TIMEOUT(AuthFailureSemantics.TOKEN_TIMEOUT),
    BE_REPLACED(AuthFailureSemantics.BE_REPLACED),
    KICK_OUT(AuthFailureSemantics.KICK_OUT),
    ACCOUNT_DISABLED(AuthFailureSemantics.ACCOUNT_DISABLED),
    ACCOUNT_BANNED(AuthFailureSemantics.ACCOUNT_BANNED);

    private final AuthFailureSemantics semantics;

    AuthenticationFailure(AuthFailureSemantics semantics) {
        this.semantics = semantics;
    }

    public ResultCodeEnum code() {
        return semantics.codeEnum();
    }

    public AuthFailureSemantics semantics() {
        return semantics;
    }

    public static AuthenticationFailure fromNotLoginType(String type) {
        return switch (AuthFailureSemantics.forNotLoginType(type)) {
            case BE_REPLACED -> BE_REPLACED;
            case KICK_OUT -> KICK_OUT;
            case TOKEN_TIMEOUT -> TOKEN_TIMEOUT;
            default -> INVALID_TOKEN;
        };
    }

    public static AuthenticationFailure fromDisableTime(long disableTime) {
        return disableTime > 0 ? ACCOUNT_BANNED : ACCOUNT_DISABLED;
    }
}
