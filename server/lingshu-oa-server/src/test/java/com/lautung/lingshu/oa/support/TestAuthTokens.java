package com.lautung.lingshu.oa.support;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.temp.SaTempUtil;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 合同测试专用的 Sa-Token 令牌夹具（#352 替换旧 JwtHelper 夹具）。
 */
@Component
@Profile("test")
public class TestAuthTokens {

    private final TokenSessionService tokenSessionService;

    public TestAuthTokens(TokenSessionService tokenSessionService) {
        this.tokenSessionService = tokenSessionService;
    }

    public String token(long userId, String username) {
        return tokenSessionService.issueAccessTokenForTest(userId, username, username);
    }

    public String sessionIdOf(String accessToken) {
        SaSession ts = StpUtil.stpLogic.getTokenSessionByToken(accessToken, false);
        return ts == null ? null : ts.getString(TokenSessionService.KEY_SESSION_ID);
    }

    /** 模拟 Access Token 自然过期（保留 Refresh Token）。 */
    public void expireAccessToken(String accessToken) {
        SaManager.getSaTokenDao().delete(StpUtil.stpLogic.splicingKeyTokenValue(accessToken));
        SaManager.getSaTokenDao().deleteObject(StpUtil.stpLogic.splicingKeyTokenSession(accessToken));
    }

    /** 生成一个已失效的 Refresh Token，用于测试过期续期拒绝语义。 */
    public String expiredRefreshToken(long userId) {
        String token = SaTempUtil.createToken(String.valueOf(userId), 600L);
        SaTempUtil.deleteToken(token);
        return token;
    }
}
