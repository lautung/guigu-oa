package com.lautung.lingshu.oa.security.session;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.temp.SaTempUtil;
import com.lautung.lingshu.oa.security.revocation.TokenRevocation;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sa-Token 有状态双令牌生命周期服务（#352）：
 * <ul>
 *     <li>Access Token（2 小时）由 {@link StpUtil} 管理，承载 {@code sessionId} 与登录快照。</li>
 *     <li>Refresh Token（7 天固定有效期、不轮换）由带索引 {@link SaTempUtil} 管理，并与 Access Token 双向配对。</li>
 *     <li>单端退出只作废该对双令牌；改密/重置密码触发全端双令牌同步失效；停用/启用联动封禁态。</li>
 * </ul>
 */
public class TokenSessionService {

    public static final long REFRESH_TOKEN_TTL_SECONDS = 7 * 24 * 60 * 60L;

    public static final String KEY_SESSION_ID = "sessionId";
    public static final String KEY_REFRESH_TOKEN = "refreshToken";
    public static final String KEY_USERNAME = "username";
    public static final String KEY_NAME = "name";
    public static final String KEY_IP = "ip";
    public static final String KEY_USER_AGENT = "userAgent";
    public static final String KEY_TOKEN_VERSION = "tokenVersion";
    public static final String KEY_ROTATED = "rotated";
    public static final String KEY_SKIP_ONLINE_REGISTER = "skipOnlineRegister";

    private static final String REFRESH_PAIR_PREFIX = "satoken:refresh-pair:";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final OnlineSessionRegistry onlineSessionRegistry;
    private final TokenRevocation tokenRevocation;

    public TokenSessionService(
            OnlineSessionRegistry onlineSessionRegistry,
            TokenRevocation tokenRevocation
    ) {
        this.onlineSessionRegistry = onlineSessionRegistry;
        this.tokenRevocation = tokenRevocation;
    }

    public record TokenPair(String token, String refreshToken, String sessionId) {
    }

    public TokenPair issueTokens(
            Long userId,
            String username,
            String name,
            String ip,
            String userAgent,
            long tokenVersion
    ) {
        String sessionId = UUID.randomUUID().toString();
        SaLoginParameter loginParameter = new SaLoginParameter()
                .setRightNowCreateTokenSession(true)
                .setTerminalExtra(KEY_SESSION_ID, sessionId)
                .setTerminalExtra(KEY_USERNAME, username)
                .setTerminalExtra(KEY_NAME, name)
                .setTerminalExtra(KEY_IP, ip)
                .setTerminalExtra(KEY_USER_AGENT, userAgent == null ? "" : userAgent)
                .setTerminalExtra(KEY_TOKEN_VERSION, tokenVersion);

        String accessToken = loginAndGetToken(userId, loginParameter);
        String refreshToken = SaTempUtil.createToken(String.valueOf(userId), REFRESH_TOKEN_TTL_SECONDS, true);

        writeTokenSessionMetadata(accessToken, sessionId, refreshToken, username, name, ip, userAgent, tokenVersion);
        saveRefreshPair(refreshToken, accessToken, sessionId, userId, username, name, ip, userAgent,
                tokenVersion, REFRESH_TOKEN_TTL_SECONDS);

        return new TokenPair(accessToken, refreshToken, sessionId);
    }

    public Long parseRefreshTokenUserId(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return null;
        }
        Object value = SaTempUtil.parseToken(refreshToken.trim());
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public boolean isDisabled(Long userId) {
        return userId != null && StpUtil.isDisable(userId);
    }

    public TokenPair refresh(
            String refreshToken,
            Long userId,
            String username,
            String name,
            long tokenVersion
    ) {
        Map<String, Object> pair = getRefreshPair(refreshToken);
        String oldAccessToken = pair == null ? null : asString(pair.get("accessToken"));
        String sessionId = pair == null ? null : asString(pair.get(KEY_SESSION_ID));
        if (!StringUtils.hasText(sessionId)) {
            sessionId = UUID.randomUUID().toString();
        }
        String ip = pair == null ? "" : asString(pair.get(KEY_IP));
        String userAgent = pair == null ? "" : asString(pair.get(KEY_USER_AGENT));

        if (StringUtils.hasText(oldAccessToken)) {
            SaSession oldTokenSession = StpUtil.stpLogic.getTokenSessionByToken(oldAccessToken, false);
            if (oldTokenSession != null) {
                oldTokenSession.set(KEY_ROTATED, Boolean.TRUE);
            }
            StpUtil.logoutByTokenValue(oldAccessToken);
        }

        SaLoginParameter loginParameter = new SaLoginParameter()
                .setRightNowCreateTokenSession(true)
                .setTerminalExtra(KEY_SKIP_ONLINE_REGISTER, Boolean.TRUE);
        String newAccessToken = loginAndGetToken(userId, loginParameter);
        writeTokenSessionMetadata(newAccessToken, sessionId, refreshToken, username, name, ip, userAgent, tokenVersion);

        long remainingTtl = SaTempUtil.getTimeout(refreshToken);
        if (remainingTtl > 0 || remainingTtl == -1) {
            saveRefreshPair(refreshToken, newAccessToken, sessionId, userId, username, name, ip, userAgent,
                    tokenVersion, remainingTtl);
        }
        return new TokenPair(newAccessToken, refreshToken, sessionId);
    }

    public void logout(String accessToken, String refreshToken) {
        Set<String> sessionIds = new LinkedHashSet<>();
        Set<String> accessTokens = new LinkedHashSet<>();
        Set<String> refreshTokens = new LinkedHashSet<>();

        if (StringUtils.hasText(accessToken)) {
            String trimmedAccess = accessToken.trim();
            accessTokens.add(trimmedAccess);
            SaSession ts = StpUtil.stpLogic.getTokenSessionByToken(trimmedAccess, false);
            if (ts != null) {
                String sid = ts.getString(KEY_SESSION_ID);
                if (StringUtils.hasText(sid)) {
                    sessionIds.add(sid);
                }
                String pairedRefresh = ts.getString(KEY_REFRESH_TOKEN);
                if (StringUtils.hasText(pairedRefresh)) {
                    refreshTokens.add(pairedRefresh);
                }
            }
        }

        if (StringUtils.hasText(refreshToken)) {
            String trimmedRefresh = refreshToken.trim();
            refreshTokens.add(trimmedRefresh);
            Map<String, Object> pair = getRefreshPair(trimmedRefresh);
            if (pair != null) {
                String sid = asString(pair.get(KEY_SESSION_ID));
                if (StringUtils.hasText(sid)) {
                    sessionIds.add(sid);
                }
                String pairedAccess = asString(pair.get("accessToken"));
                if (StringUtils.hasText(pairedAccess)) {
                    accessTokens.add(pairedAccess);
                }
            }
        }

        Set<String> handledSessions = new LinkedHashSet<>();
        for (String token : accessTokens) {
            if (StpUtil.getLoginIdByToken(token) != null) {
                SaSession ts = StpUtil.stpLogic.getTokenSessionByToken(token, false);
                if (ts != null) {
                    String sid = ts.getString(KEY_SESSION_ID);
                    if (StringUtils.hasText(sid)) {
                        handledSessions.add(sid);
                    }
                }
                StpUtil.logoutByTokenValue(token);
            }
        }
        for (String rt : refreshTokens) {
            deleteRefreshToken(rt);
        }
        for (String sid : sessionIds) {
            tokenRevocation.revoke(sid);
            if (!handledSessions.contains(sid)) {
                onlineSessionRegistry.remove(sid);
            }
        }
    }

    public void invalidateAllForUser(Long userId) {
        if (userId == null) {
            return;
        }
        StpUtil.logout(userId);
        List<String> tempTokens = SaTempUtil.getTempTokenList(String.valueOf(userId));
        if (tempTokens != null && !tempTokens.isEmpty()) {
            for (String rt : List.copyOf(tempTokens)) {
                Map<String, Object> pair = getRefreshPair(rt);
                if (pair != null) {
                    String sid = asString(pair.get(KEY_SESSION_ID));
                    if (StringUtils.hasText(sid)) {
                        onlineSessionRegistry.remove(sid);
                    }
                }
                deleteRefreshToken(rt);
            }
        }
    }

    public void disableUser(Long userId) {
        if (userId != null) {
            StpUtil.disable(userId, -1);
        }
    }

    public void enableUser(Long userId) {
        if (userId != null) {
            StpUtil.untieDisable(userId);
        }
    }

    public void deleteRefreshToken(String refreshToken) {
        deleteRefreshTokenAndPair(refreshToken);
    }

    public static void deleteRefreshTokenAndPair(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }
        String trimmed = refreshToken.trim();
        SaManager.getSaTokenDao().delete(refreshPairKey(trimmed));
        SaTempUtil.deleteToken(trimmed);
    }

    /**
     * 测试支持：脱离 HTTP 请求上下文直接签发合法的 Sa-Token Access Token。
     */
    public String issueAccessTokenForTest(Long userId, String username, String name) {
        String sessionId = UUID.randomUUID().toString();
        SaLoginParameter loginParameter = new SaLoginParameter()
                .setRightNowCreateTokenSession(true)
                .setTerminalExtra(KEY_SKIP_ONLINE_REGISTER, Boolean.TRUE);
        String accessToken = StpUtil.stpLogic.createLoginSession(userId, loginParameter);
        writeTokenSessionMetadata(accessToken, sessionId, null, username, name, "", "", 0L);
        return accessToken;
    }

    public static String refreshPairKey(String refreshToken) {
        return REFRESH_PAIR_PREFIX + refreshToken;
    }

    private String loginAndGetToken(Long userId, SaLoginParameter loginParameter) {
        if (SaHolder.getContext().isValid()) {
            StpUtil.login(userId, loginParameter);
            return StpUtil.getTokenValue();
        }
        return StpUtil.stpLogic.createLoginSession(userId, loginParameter);
    }

    private void writeTokenSessionMetadata(
            String accessToken,
            String sessionId,
            String refreshToken,
            String username,
            String name,
            String ip,
            String userAgent,
            long tokenVersion
    ) {
        SaSession tokenSession = StpUtil.getTokenSessionByToken(accessToken);
        tokenSession.set(KEY_SESSION_ID, sessionId);
        if (StringUtils.hasText(refreshToken)) {
            tokenSession.set(KEY_REFRESH_TOKEN, refreshToken);
        }
        if (username != null) {
            tokenSession.set(KEY_USERNAME, username);
        }
        if (name != null) {
            tokenSession.set(KEY_NAME, name);
        }
        if (ip != null) {
            tokenSession.set(KEY_IP, ip);
        }
        tokenSession.set(KEY_USER_AGENT, userAgent == null ? "" : userAgent);
        tokenSession.set(KEY_TOKEN_VERSION, tokenVersion);
    }

    private void saveRefreshPair(
            String refreshToken,
            String accessToken,
            String sessionId,
            Long userId,
            String username,
            String name,
            String ip,
            String userAgent,
            long tokenVersion,
            long timeoutSeconds
    ) {
        Map<String, Object> pair = new LinkedHashMap<>();
        pair.put("accessToken", accessToken);
        pair.put(KEY_SESSION_ID, sessionId);
        pair.put("userId", userId);
        pair.put(KEY_USERNAME, username == null ? "" : username);
        pair.put(KEY_NAME, name == null ? "" : name);
        pair.put(KEY_IP, ip == null ? "" : ip);
        pair.put(KEY_USER_AGENT, userAgent == null ? "" : userAgent);
        pair.put(KEY_TOKEN_VERSION, tokenVersion);
        SaManager.getSaTokenDao().set(
                refreshPairKey(refreshToken),
                OBJECT_MAPPER.writeValueAsString(pair),
                timeoutSeconds);
    }

    private Map<String, Object> getRefreshPair(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            return null;
        }
        String json = SaManager.getSaTokenDao().get(refreshPairKey(refreshToken.trim()));
        if (!StringUtils.hasText(json)) {
            return null;
        }
        return OBJECT_MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {});
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
