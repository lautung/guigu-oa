package com.lautung.lingshu.oa.framework.config.exception;

import cn.dev33.satoken.exception.DisableServiceException;
import cn.dev33.satoken.exception.NotLoginException;
import com.lautung.lingshu.oa.common.exception.BackofficeAccessDeniedException;
import com.lautung.lingshu.oa.common.result.Result;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    }

    @Test
    void mapsDisableServiceExceptionToCode209() {
        DisableServiceException ex = new DisableServiceException("login", 1L, "login", 1, 1, -1);

        Result<?> result = handler.error(ex);

        assertEquals(209, result.getCode());
        assertEquals("账号已停用", result.getMessage());
    }
}
