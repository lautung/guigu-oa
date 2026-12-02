package com.lautung.lingshu.oa.security.filter;

import com.lautung.lingshu.oa.common.jwt.JwtHelper;
import com.lautung.lingshu.oa.common.result.ResponseUtil;
import com.lautung.lingshu.oa.common.result.Result;
import com.lautung.lingshu.oa.common.validation.ValidationMessages;
import com.lautung.lingshu.oa.security.custom.AccountStatus;
import com.lautung.lingshu.oa.security.custom.CustomUser;
import com.lautung.lingshu.oa.security.address.ClientAddressResolver;
import com.lautung.lingshu.oa.security.login.InvalidLoginInputException;
import com.lautung.lingshu.oa.security.login.LoginAttemptLimiter;
import com.lautung.lingshu.oa.security.login.LoginAudit;
import com.lautung.lingshu.oa.security.login.LoginEvent;
import com.lautung.lingshu.oa.security.login.LoginEventType;
import com.lautung.lingshu.oa.security.response.AuthenticationFailure;
import com.lautung.lingshu.oa.security.response.AuthenticationRejections;
import com.lautung.lingshu.oa.security.session.OnlineSessionLogin;
import com.lautung.lingshu.oa.security.session.OnlineSessionRegistry;
import com.lautung.lingshu.oa.vo.system.LoginVo;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class TokenLoginFilter extends UsernamePasswordAuthenticationFilter {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final JwtHelper jwtHelper;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final ClientAddressResolver clientAddressResolver;
    private final Validator validator;
    private final LoginAudit loginAudit;
    private final OnlineSessionRegistry onlineSessionRegistry;

    public TokenLoginFilter(
            AuthenticationManager authenticationManager,
            JwtHelper jwtHelper,
            LoginAttemptLimiter loginAttemptLimiter,
            ClientAddressResolver clientAddressResolver,
            Validator validator,
            LoginAudit loginAudit,
            OnlineSessionRegistry onlineSessionRegistry
    ) {
        this.setAuthenticationManager(authenticationManager);
        this.jwtHelper = jwtHelper;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clientAddressResolver = clientAddressResolver;
        this.validator = validator;
        this.loginAudit = loginAudit;
        this.onlineSessionRegistry = onlineSessionRegistry;
        this.setPostOnly(false);
        this.setRequiresAuthenticationRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/admin/system/index/login"));
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request,
                                                HttpServletResponse response)
            throws AuthenticationException {
        LoginVo loginVo = readLoginVo(request);
        requireValid(loginVo);
        String username = loginVo.getUsername();
        String sourceAddress = clientAddressResolver.resolve(request);
        if (loginAttemptLimiter.isBlocked(username, sourceAddress)) {
            // Refused before the password is checked, so a locked account cannot be guessed.
            // Deliberately log-only: a locked-out attempt must not add a database row (ADR 0054).
            loginAudit.recordLogOnly(new LoginEvent(
                    LoginEventType.LOCKED, username, sourceAddress, userAgent(request), "登录尝试过于频繁，未校验密码"));
            throw new LockedException("too many failed login attempts");
        }
        try {
            Authentication authenticationToken =
                    new UsernamePasswordAuthenticationToken(username, loginVo.getPassword());
            return this.getAuthenticationManager().authenticate(authenticationToken);
        } catch (AuthenticationException e) {
            if (!(e instanceof InternalAuthenticationServiceException)) {
                // A lookup or database outage is not a guessed password and must not count towards
                // the limit; a wrong password and an unknown username both arrive as BadCredentials.
                loginAttemptLimiter.recordFailure(username, sourceAddress, userAgent(request));
            }
            throw e;
        }
    }

    private LoginVo readLoginVo(HttpServletRequest request) {
        try {
            LoginVo loginVo = objectMapper.readValue(request.getInputStream(), LoginVo.class);
            return loginVo == null ? new LoginVo() : loginVo;
        } catch (IOException | JacksonException e) {
            throw new InvalidLoginInputException("请输入用户名和密码");
        }
    }

    private void requireValid(LoginVo loginVo) {
        Set<ConstraintViolation<LoginVo>> violations = validator.validate(loginVo);
        if (violations.isEmpty()) {
            return;
        }
        String message = ValidationMessages.join(violations.stream()
                .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .toList());
        throw new InvalidLoginInputException(message);
    }

    @Override
    protected void successfulAuthentication(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain chain,
                                            Authentication auth)
            throws IOException, ServletException {
        String username = auth.getName();
        String sourceAddress = clientAddressResolver.resolve(request);
        String userAgent = userAgent(request);
        if (loginAttemptLimiter.isBlocked(username, sourceAddress)) {
            // A concurrent request may have locked the account while this password was checked.
            // Log-only: the password was checked but no token is issued (ADR 0054).
            loginAudit.recordLogOnly(new LoginEvent(
                    LoginEventType.LOCKED, username, sourceAddress, userAgent, "登录尝试过于频繁，未签发令牌"));
            AuthenticationRejections.write(response, AuthenticationFailure.INVALID_TOKEN, TOO_FREQUENT_MESSAGE);
            return;
        }
        CustomUser customUser = (CustomUser) auth.getPrincipal();
        if (!AccountStatus.isEnabled(customUser.getSysUser().getStatus())) {
            // Disabled is not a guessed password (ADR 0023): it does not count, but audit keeps a row.
            loginAudit.record(new LoginEvent(
                    LoginEventType.FAILURE, username, sourceAddress, userAgent, "账号已停用"));
            AuthenticationRejections.write(response, AuthenticationFailure.ACCOUNT_DISABLED);
            return;
        }
        loginAttemptLimiter.recordSuccess(username, sourceAddress);
        JwtHelper.TokenPair tokenPair = jwtHelper.createTokenPair(
                customUser.getSysUser().getId(),
                customUser.getSysUser().getUsername(),
                customUser.getSysUser().tokenVersionOrDefault());
        // 与审计 SUCCESS 同点登记（ADR 0060）：一次登录一行，姓名是登录时快照。
        onlineSessionRegistry.register(new OnlineSessionLogin(
                tokenPair.sessionId(),
                customUser.getSysUser().getId(),
                customUser.getSysUser().getUsername(),
                customUser.getSysUser().getName(),
                sourceAddress,
                userAgent,
                customUser.getSysUser().tokenVersionOrDefault()));
        loginAudit.record(new LoginEvent(LoginEventType.SUCCESS, username, sourceAddress, userAgent, null));

        Map<String, Object> map = new HashMap<>();
        map.put("token", tokenPair.token());
        map.put("refreshToken", tokenPair.refreshToken());
        ResponseUtil.out(response, Result.ok(map));
    }

    private static String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }

    @Override
    protected void unsuccessfulAuthentication(HttpServletRequest request,
                                              HttpServletResponse response,
                                              AuthenticationException failed)
            throws IOException, ServletException {
        if (failed instanceof InvalidLoginInputException invalidInput) {
            AuthenticationRejections.write(response, AuthenticationFailure.INVALID_TOKEN, invalidInput.getMessage());
            return;
        }
        if (failed instanceof LockedException) {
            AuthenticationRejections.write(response, AuthenticationFailure.INVALID_TOKEN, TOO_FREQUENT_MESSAGE);
            return;
        }
        AuthenticationRejections.write(response, AuthenticationFailure.INVALID_TOKEN);
    }

    /**
     * Same code as a wrong password; only the advice differs, and the thresholds apply to
     * unknown usernames too, so the message never reveals whether the user exists.
     */
    private static final String TOO_FREQUENT_MESSAGE = "登录尝试过于频繁，请稍后再试";
}
