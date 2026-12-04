package com.lautung.lingshu.oa.security.session;

import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListenerForSimple;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.util.StringUtils;

/**
 * Sa-Token 会话生命周期事件监听器（#352 过渡桥接，#353 下线旧登记表）：
 * <ul>
 *     <li>登录事件同步登记 {@link OnlineSessionRegistry}。</li>
 *     <li>注销/踢出/顶号前清理配对 Refresh Token 并移除在线会话登记（refresh 轮换旧 Access Token 除外）。</li>
 * </ul>
 */
public class SaTokenSessionListener extends SaTokenListenerForSimple implements DisposableBean {

    private final OnlineSessionRegistry onlineSessionRegistry;

    public SaTokenSessionListener(OnlineSessionRegistry onlineSessionRegistry) {
        this.onlineSessionRegistry = onlineSessionRegistry;
    }

    @Override
    public void doLogin(String loginType, Object loginId, String tokenValue, SaLoginParameter loginParameter) {
        if (loginParameter == null) {
            return;
        }
        if (Boolean.TRUE.equals(loginParameter.getTerminalExtra(TokenSessionService.KEY_SKIP_ONLINE_REGISTER))) {
            return;
        }
        String sessionId = asString(loginParameter.getTerminalExtra(TokenSessionService.KEY_SESSION_ID));
        Long userId = parseLong(loginId);
        if (!StringUtils.hasText(sessionId) || userId == null) {
            return;
        }
        String username = asString(loginParameter.getTerminalExtra(TokenSessionService.KEY_USERNAME));
        String name = asString(loginParameter.getTerminalExtra(TokenSessionService.KEY_NAME));
        String ip = asString(loginParameter.getTerminalExtra(TokenSessionService.KEY_IP));
        String userAgent = asString(loginParameter.getTerminalExtra(TokenSessionService.KEY_USER_AGENT));
        long tokenVersion = parseLongOrZero(loginParameter.getTerminalExtra(TokenSessionService.KEY_TOKEN_VERSION));
        onlineSessionRegistry.register(new OnlineSessionLogin(
                sessionId, userId, username, name, ip, userAgent, tokenVersion));
    }

    @Override
    public void doBeforeLogout(
            String loginType, Object loginId, String tokenValue, SaLogoutParameter logoutParameter) {
        onTokenInvalidated(tokenValue);
    }

    @Override
    public void doBeforeKickout(
            String loginType, Object loginId, String tokenValue, SaLogoutParameter logoutParameter) {
        onTokenInvalidated(tokenValue);
    }

    @Override
    public void doBeforeReplaced(
            String loginType, Object loginId, String tokenValue, SaLogoutParameter logoutParameter) {
        onTokenInvalidated(tokenValue);
    }

    @Override
    public void destroy() {
        SaTokenEventCenter.removeListener(this);
    }

    private void onTokenInvalidated(String tokenValue) {
        if (!StringUtils.hasText(tokenValue)) {
            return;
        }
        SaSession tokenSession = StpUtil.stpLogic.getTokenSessionByToken(tokenValue, false);
        if (tokenSession == null) {
            return;
        }
        if (Boolean.TRUE.equals(tokenSession.get(TokenSessionService.KEY_ROTATED))) {
            return;
        }
        String refreshToken = tokenSession.getString(TokenSessionService.KEY_REFRESH_TOKEN);
        if (StringUtils.hasText(refreshToken)) {
            TokenSessionService.deleteRefreshTokenAndPair(refreshToken);
        }
        String sessionId = tokenSession.getString(TokenSessionService.KEY_SESSION_ID);
        if (StringUtils.hasText(sessionId)) {
            onlineSessionRegistry.remove(sessionId);
        }
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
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

    private static long parseLongOrZero(Object value) {
        Long parsed = parseLong(value);
        return parsed == null ? 0L : parsed;
    }
}
