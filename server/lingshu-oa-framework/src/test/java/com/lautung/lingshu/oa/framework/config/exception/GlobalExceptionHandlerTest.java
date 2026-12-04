package com.lautung.lingshu.oa.framework.config.exception;

import com.lautung.lingshu.oa.common.exception.BackofficeAccessDeniedException;
import com.lautung.lingshu.oa.common.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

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
    void keepsAccessDeniedExceptionMappedToCode205() throws AccessDeniedException {
        Result<?> result = handler.error(new AccessDeniedException("denied"));

        assertEquals(205, result.getCode());
        assertEquals("没有操作权限", result.getMessage());
    }
}
