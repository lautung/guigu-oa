package com.lautung.lingshu.oa.security.config;

import com.lautung.lingshu.oa.security.address.ClientAddressResolver;
import com.lautung.lingshu.oa.security.address.TrustedProxyClientAddressResolver;
import com.lautung.lingshu.oa.security.filter.SaTokenAuthFilter;
import com.lautung.lingshu.oa.security.login.LoginAttemptLimiter;
import com.lautung.lingshu.oa.security.login.LoginAttemptPolicy;
import com.lautung.lingshu.oa.security.login.LoginAudit;
import com.lautung.lingshu.oa.security.login.RedisLoginAttemptLimiter;
import com.lautung.lingshu.oa.security.login.Slf4jLoginAudit;
import com.lautung.lingshu.oa.security.password.HutoolBcryptPasswordCodec;
import com.lautung.lingshu.oa.security.password.PasswordCodec;
import com.lautung.lingshu.oa.security.revocation.RedisTokenRevocation;
import com.lautung.lingshu.oa.security.revocation.TokenRevocation;
import com.lautung.lingshu.oa.security.session.OnlineSessionRegistry;
import com.lautung.lingshu.oa.security.session.RedisOnlineSessionRegistry;
import com.lautung.lingshu.oa.security.session.SaTokenSessionListener;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.Clock;
import java.util.EnumSet;

@Configuration
public class SaTokenSecurityConfig {

    /**
     * 来源地址的唯一解析（#262）：默认空配置 = 不信任任何转发头，只信 socket 对端；
     * 只有直接对端落在 {@code lingshu.oa.security.trusted-proxies} 的 CIDR 内才读头。
     */
    @Bean
    public ClientAddressResolver clientAddressResolver(
            @Value("${lingshu.oa.security.trusted-proxies:}") String trustedProxies
    ) {
        return new TrustedProxyClientAddressResolver(trustedProxies);
    }

    @Bean
    public PasswordCodec passwordCodec() {
        return new HutoolBcryptPasswordCodec();
    }

    @Bean
    public TokenRevocation tokenRevocation(RedisTemplate<String, String> redisTemplate) {
        return new RedisTokenRevocation(redisTemplate);
    }

    /** 在线会话登记端口（ADR 0060）：登录写登记、核验写最后活跃、强退 = 吊销 + 注销。 */
    @Bean
    public OnlineSessionRegistry onlineSessionRegistry(
            RedisTemplate<String, String> redisTemplate,
            TokenRevocation tokenRevocation
    ) {
        return new RedisOnlineSessionRegistry(redisTemplate, tokenRevocation);
    }

    @Bean
    public TokenSessionService tokenSessionService(
            OnlineSessionRegistry onlineSessionRegistry,
            TokenRevocation tokenRevocation
    ) {
        return new TokenSessionService(onlineSessionRegistry, tokenRevocation);
    }

    @Bean
    public SaTokenSessionListener saTokenSessionListener(OnlineSessionRegistry onlineSessionRegistry) {
        return new SaTokenSessionListener(onlineSessionRegistry);
    }

    @Bean
    public FilterRegistrationBean<SaTokenAuthFilter> saTokenAuthFilter(
            TokenRevocation tokenRevocation,
            OnlineSessionRegistry onlineSessionRegistry
    ) {
        FilterRegistrationBean<SaTokenAuthFilter> registration =
                new FilterRegistrationBean<>(new SaTokenAuthFilter(tokenRevocation, onlineSessionRegistry));
        registration.addUrlPatterns("/*");
        registration.setOrder(0);
        registration.setDispatcherTypes(EnumSet.of(DispatcherType.REQUEST));
        return registration;
    }

    @Bean
    public Clock loginAttemptClock() {
        return Clock.systemUTC();
    }

    @Bean
    public LoginAttemptLimiter loginAttemptLimiter(
            RedisTemplate<String, String> redisTemplate,
            Clock loginAttemptClock,
            ObjectProvider<LoginAudit> loginAudit
    ) {
        return new RedisLoginAttemptLimiter(
                redisTemplate,
                LoginAttemptPolicy.account(),
                LoginAttemptPolicy.source(),
                auditOrFallback(loginAudit),
                loginAttemptClock);
    }

    private static LoginAudit auditOrFallback(ObjectProvider<LoginAudit> loginAudit) {
        return loginAudit.getIfAvailable(Slf4jLoginAudit::new);
    }
}
