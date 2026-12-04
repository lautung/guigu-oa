package com.lautung.lingshu.oa.common.exception;

/**
 * 后台门禁校验拒绝异常，由 {@code GlobalExceptionHandler} 统一映射为 HTTP 200 + code 205。
 */
public class BackofficeAccessDeniedException extends RuntimeException {

    public BackofficeAccessDeniedException() {
        super("没有操作权限");
    }

    public BackofficeAccessDeniedException(String message) {
        super(message);
    }
}
