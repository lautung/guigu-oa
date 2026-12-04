package com.lautung.lingshu.oa.common.result;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 认证与二级认证失败的语义映射（#354）：供安全过滤器、登录/续期端点与全局异常处理器共用，
 * 统一输出 {@code code}、细分提示文案与 {@code data.reason}。
 */
public enum AuthFailureSemantics {

    INVALID_TOKEN(ResultCodeEnum.LOGIN_ERROR, "INVALID_TOKEN", ResultCodeEnum.LOGIN_ERROR.getMessage()),
    TOKEN_TIMEOUT(ResultCodeEnum.LOGIN_ERROR, "TOKEN_TIMEOUT", ResultCodeEnum.LOGIN_ERROR.getMessage()),
    BE_REPLACED(ResultCodeEnum.LOGIN_ERROR, "BE_REPLACED", "账号已在其他设备登录，当前会话已被顶下线"),
    KICK_OUT(ResultCodeEnum.LOGIN_ERROR, "KICK_OUT", "当前会话已被管理员强制下线"),
    ACCOUNT_DISABLED(ResultCodeEnum.ACCOUNT_DISABLED, "ACCOUNT_DISABLED", ResultCodeEnum.ACCOUNT_DISABLED.getMessage()),
    ACCOUNT_BANNED(ResultCodeEnum.ACCOUNT_DISABLED, "ACCOUNT_BANNED", "账号已被临时封禁");

    public static final String DEFAULT_SAFE_SERVICE = "default";
    private static final String SAFE_AUTH_REQUIRED_REASON = "SAFE_AUTH_REQUIRED";

    private final ResultCodeEnum codeEnum;
    private final String reason;
    private final String message;

    AuthFailureSemantics(ResultCodeEnum codeEnum, String reason, String message) {
        this.codeEnum = codeEnum;
        this.reason = reason;
        this.message = message;
    }

    public ResultCodeEnum codeEnum() {
        return codeEnum;
    }

    public String reason() {
        return reason;
    }

    public String message() {
        return message;
    }

    public Result<Map<String, Object>> toResult(String messageOverride) {
        Map<String, Object> data = Map.of("reason", reason);
        String resolvedMessage = messageOverride != null ? messageOverride : message;
        return Result.build(data, codeEnum).message(resolvedMessage);
    }

    public static AuthFailureSemantics forNotLoginType(String type) {
        if ("-4".equals(type)) {
            return BE_REPLACED;
        }
        if ("-5".equals(type)) {
            return KICK_OUT;
        }
        if ("-3".equals(type)) {
            return TOKEN_TIMEOUT;
        }
        return INVALID_TOKEN;
    }

    public static AuthFailureSemantics forDisableTime(long disableTime) {
        return disableTime > 0 ? ACCOUNT_BANNED : ACCOUNT_DISABLED;
    }

    public static Result<Map<String, Object>> safeAuthRequired(String service) {
        String resolvedService = (service == null || service.isBlank()) ? DEFAULT_SAFE_SERVICE : service.trim();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reason", SAFE_AUTH_REQUIRED_REASON);
        data.put("service", resolvedService);
        return Result.build(data, ResultCodeEnum.SAFE_AUTH_REQUIRED);
    }
}
