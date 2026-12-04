package com.lautung.lingshu.oa.security.filter;

import cn.dev33.satoken.exception.DisableServiceException;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.lautung.lingshu.oa.security.config.PublicApiPaths;
import com.lautung.lingshu.oa.security.custom.LoginUserInfoHelper;
import com.lautung.lingshu.oa.security.response.AuthenticationFailure;
import com.lautung.lingshu.oa.security.response.AuthenticationRejections;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Sa-Token 请求认证过滤器（#352/#353）：
 * <ul>
 *     <li>在 DispatcherServlet 分发之前校验匿名白名单（含 HTTP 方法语义），确保匿名错误方法统一返回 401 + 208。</li>
 *     <li>业务请求直接基于 Sa-Token 原生会话与封禁态核验，并按 60 秒节流刷新最后活跃时间。</li>
 * </ul>
 */
public class SaTokenAuthFilter extends OncePerRequestFilter {

    private final TokenSessionService tokenSessionService;

    public SaTokenAuthFilter(TokenSessionService tokenSessionService) {
        this.tokenSessionService = tokenSessionService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (PublicApiPaths.permitsAnonymous(request.getMethod(), request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            StpUtil.checkLogin();
            Object loginId = StpUtil.getLoginId();
            StpUtil.checkDisable(loginId);

            SaSession tokenSession = StpUtil.getTokenSession();
            String sessionId = tokenSession == null
                    ? null
                    : tokenSession.getString(TokenSessionService.KEY_SESSION_ID);
            if (!StringUtils.hasText(sessionId)) {
                sessionId = StpUtil.getTokenValue();
            }
            tokenSessionService.touch(tokenSession);

            Long userId = parseLong(loginId);
            String username = tokenSession == null
                    ? null
                    : tokenSession.getString(TokenSessionService.KEY_USERNAME);
            LoginUserInfoHelper.bindRequestContext(userId, username, sessionId);

            filterChain.doFilter(request, response);
        } catch (NotLoginException e) {
            AuthenticationRejections.write(response, AuthenticationFailure.fromNotLoginType(e.getType()));
        } catch (DisableServiceException e) {
            AuthenticationRejections.write(response, AuthenticationFailure.fromDisableTime(e.getDisableTime()));
        }
    }

    private static Long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
