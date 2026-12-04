package com.lautung.lingshu.oa.security.session;

import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListenerForSimple;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.util.StringUtils;

/**
 * Sa-Token 会话生命周期事件监听器（#353）：
 * <ul>
 *     <li>注销/踢出/顶号前同步清理配对 Refresh Token（refresh 轮换旧 Access Token 除外）。</li>
 * </ul>
 */
public class SaTokenSessionListener extends SaTokenListenerForSimple implements DisposableBean {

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
    }
}
