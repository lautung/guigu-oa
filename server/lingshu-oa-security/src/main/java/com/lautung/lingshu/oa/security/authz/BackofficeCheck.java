package com.lautung.lingshu.oa.security.authz;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 后台方法级门禁注解（#348）：声明接口所属的后台菜单页面绝对路径与可选按钮权限标识。
 *
 * <p>判定顺序为「页面绝对路径授权闭包优先 + 按钮权限标识」；当 {@link #permission()} 声明多个
 * 标识时采用 OR 语义（满足任意一个即放行），为空时仅校验页面授予。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface BackofficeCheck {

    /** 后台菜单页面绝对路径，例如 {@code /system/sysUser}。 */
    String value();

    /** 按钮权限标识；为空时仅校验页面授予，非空时满足任意一个即可。 */
    String[] permission() default {};
}
