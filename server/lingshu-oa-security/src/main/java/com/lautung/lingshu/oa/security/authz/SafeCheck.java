package com.lautung.lingshu.oa.security.authz;

import com.lautung.lingshu.oa.common.result.AuthFailureSemantics;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 敏感操作二级认证注解（#354）：要求当前会话在有效时间窗内通过二级认证。
 *
 * <p>在 {@link BackofficeCheck}（Order=200）之后、{@code OperLogAspect}（Order=1000）之前执行，
 * 未通过二级认证时由全局异常处理器返回 {@code code = 210}，且不产生操作日志记录。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SafeCheck {

    /** 二级认证业务标识；缺省为 {@code default}。 */
    String value() default AuthFailureSemantics.DEFAULT_SAFE_SERVICE;

    /** 建议的二级认证窗口时长（秒），缺省 120 秒。 */
    long timeoutSeconds() default 120L;
}
