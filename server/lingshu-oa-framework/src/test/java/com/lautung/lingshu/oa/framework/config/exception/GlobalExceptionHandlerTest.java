package com.lautung.lingshu.oa.framework.config.exception;

import cn.dev33.satoken.exception.DisableServiceException;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotSafeException;
import com.lautung.lingshu.oa.common.exception.BackofficeAccessDeniedException;
import com.lautung.lingshu.oa.common.result.Result;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsBackofficeAccessDeniedExceptionToCode205() {
        Result<?> result = handler.error(new BackofficeAccessDeniedException());

        assertEquals(205, result.getCode());
        assertEquals("没有操作权限", result.getMessage());
    }

    @Test
    void mapsNotLoginExceptionToCode208() {
        NotLoginException ex = NotLoginException.newInstance(
                "login", NotLoginException.NOT_TOKEN, "未能读取到有效 token", null);

        Result<?> result = handler.error(ex);

        assertEquals(208, result.getCode());
        assertEquals("认证失败", result.getMessage());
        Map<?, ?> data = assertInstanceOf(Map.class, result.getData());
        assertEquals("INVALID_TOKEN", data.get("reason"));
    }

    @Test
    void mapsReplacedAndKickOutNotLoginExceptionsWithDistinctReasons() {
        NotLoginException replaced = NotLoginException.newInstance(
                "login", NotLoginException.BE_REPLACED, "token 已被顶下线", null);
        Result<?> replacedResult = handler.error(replaced);
        assertEquals(208, replacedResult.getCode());
        assertEquals("账号已在其他设备登录，当前会话已被顶下线", replacedResult.getMessage());
        assertEquals("BE_REPLACED", assertInstanceOf(Map.class, replacedResult.getData()).get("reason"));

        NotLoginException kickedOut = NotLoginException.newInstance(
                "login", NotLoginException.KICK_OUT, "token 已被踢下线", null);
        Result<?> kickOutResult = handler.error(kickedOut);
        assertEquals(208, kickOutResult.getCode());
        assertEquals("当前会话已被管理员强制下线", kickOutResult.getMessage());
        assertEquals("KICK_OUT", assertInstanceOf(Map.class, kickOutResult.getData()).get("reason"));
    }

    @Test
    void mapsDisableServiceExceptionToCode209() {
        DisableServiceException ex = new DisableServiceException("login", 1L, "login", 1, 1, -1);

        Result<?> result = handler.error(ex);

        assertEquals(209, result.getCode());
        assertEquals("账号已停用", result.getMessage());
        assertEquals("ACCOUNT_DISABLED", assertInstanceOf(Map.class, result.getData()).get("reason"));
    }

    @Test
    void mapsTemporaryBanDisableServiceExceptionToAccountBannedReason() {
        DisableServiceException ex = new DisableServiceException("login", 1L, "login", 1, 1, 300);

        Result<?> result = handler.error(ex);

        assertEquals(209, result.getCode());
        assertEquals("账号已被临时封禁", result.getMessage());
        assertEquals("ACCOUNT_BANNED", assertInstanceOf(Map.class, result.getData()).get("reason"));
    }

    @Test
    void mapsNotSafeExceptionToCode210WithReasonAndService() {
        NotSafeException ex = new NotSafeException("login", "token-1", "resetPwd");

        Result<?> result = handler.error(ex);

        assertEquals(210, result.getCode());
        assertEquals("敏感操作需要二级认证", result.getMessage());
        Map<?, ?> data = assertInstanceOf(Map.class, result.getData());
        assertEquals("SAFE_AUTH_REQUIRED", data.get("reason"));
        assertEquals("resetPwd", data.get("service"));
    }
}
