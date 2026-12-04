package com.lautung.lingshu.oa.security.authz;

import com.lautung.lingshu.oa.common.exception.BackofficeAccessDeniedException;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;

/**
 * {@link BackofficeCheck} 的 AOP 拦截切面（#348）。
 *
 * <p>执行顺序与方法安全 {@code PRE_AUTHORIZE}（200）同阶，严格早于 {@code OperLogAspect}（1000）
 * 且在 MVC {@code @Valid} 参数解析之后运行，保证参数校验失败（201）先于门禁（205），且被门禁拒绝的
 * 写请求不会产生操作日志记录。
 */
@Aspect
@Component
@Order(BackofficeAuthorizeAspect.ORDER)
public class BackofficeAuthorizeAspect {

    /** 与 Spring Security PRE_AUTHORIZE（200）同阶，严格早于 OperLogAspect（1000）。 */
    public static final int ORDER = 200;

    private final BackofficeAccessChecker accessChecker;

    public BackofficeAuthorizeAspect(BackofficeAccessChecker accessChecker) {
        this.accessChecker = accessChecker;
    }

    @Before("@annotation(backofficeCheck)")
    public void checkAccess(BackofficeCheck backofficeCheck) {
        String pagePath = backofficeCheck.value();
        String[] permissions = Arrays.stream(backofficeCheck.permission())
                .filter(StringUtils::hasText)
                .toArray(String[]::new);

        boolean allowed = switch (permissions.length) {
            case 0 -> accessChecker.isAllowed(pagePath);
            case 1 -> accessChecker.isAllowed(pagePath, permissions[0]);
            default -> accessChecker.isAllowedAny(pagePath, permissions);
        };
        if (!allowed) {
            throw new BackofficeAccessDeniedException();
        }
    }
}
