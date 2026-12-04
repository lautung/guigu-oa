package com.lautung.lingshu.oa.security.authz;

import cn.dev33.satoken.stp.StpUtil;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * {@link SafeCheck} 的 AOP 拦截切面（#354）。
 *
 * <p>执行顺序（210）严格晚于 {@link BackofficeAuthorizeAspect}（200）且早于 {@code OperLogAspect}（1000），
 * 保证权限拒绝优先于二级认证提示，且未通过二级认证的敏感写请求不会产生操作日志记录。
 */
@Aspect
@Component
@Order(SafeAuthorizeAspect.ORDER)
public class SafeAuthorizeAspect {

    /** 严格位于 BackofficeAuthorizeAspect（200）之后、OperLogAspect（1000）之前。 */
    public static final int ORDER = 210;

    @Before("@annotation(safeCheck)")
    public void checkSafe(SafeCheck safeCheck) {
        String service = TokenSessionService.normalizeSafeService(safeCheck.value());
        StpUtil.checkSafe(service);
    }
}
