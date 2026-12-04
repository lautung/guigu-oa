package com.lautung.lingshu.oa.security.config;

import com.lautung.lingshu.oa.common.jwt.JwtHelper;
import com.lautung.lingshu.oa.security.address.ClientAddressResolver;
import com.lautung.lingshu.oa.security.address.TrustedProxyClientAddressResolver;
import com.lautung.lingshu.oa.security.custom.RestAccessDeniedHandler;
import com.lautung.lingshu.oa.security.custom.RestAuthenticationEntryPoint;
import com.lautung.lingshu.oa.security.custom.UserDetailsService;
import com.lautung.lingshu.oa.security.filter.TokenAuthenticationFilter;
import com.lautung.lingshu.oa.security.filter.TokenLoginFilter;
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
import com.lautung.lingshu.oa.security.session.SessionVerifier;
import jakarta.validation.Validator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.Clock;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class WebSecurityConfig {

    @Bean
    public JwtHelper jwtHelper(@Value("${lingshu.oa.jwt.secret}") String secret) {
        return new JwtHelper(secret);
    }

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

    /**
     * 过渡期适配器（#347 -> #352）：把 Spring Security 的 {@link PasswordEncoder}
     * 委托给框架无关的 {@link PasswordCodec}，供 {@code DaoAuthenticationProvider}
     * 继续完成登录校验与历史 MD5 透明升级。
     */
    @Bean
    public PasswordEncoder passwordEncoder(PasswordCodec passwordCodec) {
        return new PasswordEncoder() {
            @Override
            public String encode(CharSequence rawPassword) {
                return passwordCodec.encode(rawPassword);
            }

            @Override
            public boolean matches(CharSequence rawPassword, String encodedPassword) {
                return passwordCodec.matches(rawPassword, encodedPassword);
            }

            @Override
            public boolean upgradeEncoding(String encodedPassword) {
                return passwordCodec.upgradeEncoding(encodedPassword);
            }
        };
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

    /** 会话核验 module（#173）：过滤器与续期端点共用的唯一凭证判定。 */
    @Bean
    public SessionVerifier sessionVerifier(
            JwtHelper jwtHelper,
            TokenRevocation tokenRevocation,
            UserDetailsService userDetailsService
    ) {
        return new SessionVerifier(jwtHelper, tokenRevocation, userDetailsService);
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

    @Bean
    public AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService,
            UserDetailsPasswordService userDetailsPasswordService,
            PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setUserDetailsPasswordService(userDetailsPasswordService);
        return new ProviderManager(provider);
    }

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            RedisTemplate<String, String> redisTemplate,
            JwtHelper jwtHelper,
            SessionVerifier sessionVerifier,
            AuthenticationManager authenticationManager,
            LoginAttemptLimiter loginAttemptLimiter,
            ClientAddressResolver clientAddressResolver,
            Validator validator,
            ObjectProvider<LoginAudit> loginAudit,
            OnlineSessionRegistry onlineSessionRegistry
    ) throws Exception {
        http
                // CSRF 保护在纯请求头认证下不成立：认证令牌只从 `token` 请求头读取
                // （TokenAuthenticationFilter），后端不读任何 Cookie，浏览器也不会把自定义头
                // 自动加到跨站请求上，因此跨站请求天然携带不了凭证。留着 CSRF 只会拒绝
                // 正常 API 调用。依据 ADR 0027（服务端不接跨源、客户端经同源代理访问 API）
                // 与 ADR 0025（状态切换与发布只用写方法、GET 路由移除）；令牌存放方式见前端
                // utils/auth.ts。
                // CodeQL 的 java/spring-disabled-csrf-protection 会持续报这一条，属已知误报：
                // 规则不看认证方式，只要见到禁用 CSRF 就报。仓库用 default setup（无 CodeQL
                // 配置文件），无法按规则排除，已在 Code Scanning 上按 `won't fix` 单条 dismiss
                // 并写明上述依据（#321）。
                .csrf(AbstractHttpConfigurer::disable)
                // 服务端不接跨源：前端经 nginx 的 /dev-api 同源代理访问 API，
                // 跨源需求由入口网关按受信来源显式放行（#141）。
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PublicApiPaths.REQUEST_MATCHERS).permitAll()
                        .anyRequest().authenticated()
                )
                // #145：未认证一律 401 + code 208（含匿名路径上的错误方法，不再 403 空体），
                // 已认证但被安全层拒绝一律 403 + code 205。
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(new RestAuthenticationEntryPoint())
                        .accessDeniedHandler(new RestAccessDeniedHandler()))
                .addFilterBefore(
                        new TokenAuthenticationFilter(sessionVerifier, redisTemplate, onlineSessionRegistry),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilter(new TokenLoginFilter(
                        authenticationManager, jwtHelper, loginAttemptLimiter, clientAddressResolver,
                        validator, auditOrFallback(loginAudit), onlineSessionRegistry))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        return http.build();
    }

    /**
     * 审计落库实现由 audit 模块供给（ADR 0054）；安全模块单独使用时退回应用日志，
     * 登录路径不因缺少 audit 模块而启动失败。
     */
    private static LoginAudit auditOrFallback(ObjectProvider<LoginAudit> loginAudit) {
        return loginAudit.getIfAvailable(Slf4jLoginAudit::new);
    }
}
