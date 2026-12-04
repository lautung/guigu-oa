package com.lautung.lingshu.oa.security.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token MVC 拦截器注册（#352）：开启注解拦截能力（为 #354 二级认证 {@code @SaCheckSafe} 等预留），
 * 不注册任何跨源映射（保持 ADR 0027 服务端零 CORS 契约）。
 */
@Configuration
public class SaTokenWebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor()).addPathPatterns("/**");
    }
}
