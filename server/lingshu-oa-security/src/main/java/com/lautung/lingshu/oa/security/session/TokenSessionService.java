package com.lautung.lingshu.oa.security.session;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.temp.SaTempUtil;
import com.lautung.lingshu.oa.common.result.AuthFailureSemantics;
import com.lautung.lingshu.oa.model.monitor.OnlineSession;
import com.lautung.lingshu.oa.model.monitor.SessionTime;
import com.lautung.lingshu.oa.security.login.UserAgentParser;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Sa-Token 有状态双令牌生命周期服务（#352/#353）：
 * <ul>
 *     <li>Access Token（2 小时）与在线会话元数据统一由 {@link StpUtil} / {@link SaSession} 管理。</li>
 *     <li>Refresh Token（7 天固定有效期、不轮换）由带索引 {@link SaTempUtil} 管理，并与 Access Token 双向配对。</li>
 *     <li>单端退出/强退与同端顶号同步作废配对 Refresh Token；改密/重置密码触发全端双令牌同步失效；停用/封禁联动 Sa-Token 封禁态。</li>
 * </ul>
 */
public class TokenSessionService {

    public static final long REFRESH_TOKEN_TTL_SECONDS = 7 * 24 * 60 * 60L;
    public static final String DEFAULT_SAFE_SERVICE = AuthFailureSemantics.DEFAULT_SAFE_SERVICE;
    public static final long DEFAULT_SAFE_TIMEOUT_SECONDS = 120L;
    static final long TOUCH_THROTTLE_MILLIS = 60_000L;

    public static final String KEY_SESSION_ID = "sessionId";
    public static final String KEY_REFRESH_TOKEN = "refreshToken";
    public static final String KEY_USERNAME = "username";
    public static final String KEY_NAME = "name";
    public static final String KEY_IP = "ip";
    public static final String KEY_USER_AGENT = "userAgent";
    public static final String KEY_BROWSER = "browser";
    public static final String KEY_OS = "os";
    public static final String KEY_LOGIN_TIME = "loginTime";
    public static final String KEY_LAST_ACTIVE = "lastActive";
    public static final String KEY_LAST_TOUCH_AT = "lastTouchAt";
    public static final String KEY_ROTATED = "rotated";

    private static final String REFRESH_PAIR_PREFIX = "satoken:refresh-pair:";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final Clock clock;

    public TokenSessionService() {
        this(Clock.systemDefaultZone());
    }

    public TokenSessionService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record TokenPair(String token, String refreshToken, String sessionId) {
    }

    public TokenPair issueTokens(
            Long userId,
            String username,
            String name,
            String ip,
            String userAgent
    ) {
        String sessionId = UUID.randomUUID().toString();
        SaLoginParameter loginParameter = new SaLoginParameter()
                .setRightNowCreateTokenSession(true);

        String accessToken = loginAndGetToken(userId, loginParameter);
        String refreshToken = SaTempUtil.createToken(String.valueOf(userId), REFRESH_TOKEN_TTL_SECONDS, true);
        String loginTime = currentSessionTime().toString();
        String normalizedUa = userAgent == null ? "" : userAgent;
        String browser = UserAgentParser.browser(normalizedUa);
        String os = UserAgentParser.os(normalizedUa);

        writeTokenSessionMetadata(
                accessToken, sessionId, refreshToken, username, name,
                ip, normalizedUa, browser, os, loginTime, loginTime);
        saveRefreshPair(
                refreshToken, accessToken, sessionId, userId, username, name,
                ip, normalizedUa, loginTime, REFRESH_TOKEN_TTL_SECONDS);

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

    public long getDisableTime(Long userId) {
        return userId == null ? -2L : StpUtil.getDisableTime(userId);
    }

    public TokenPair refresh(
            String refreshToken,
            Long userId,
            String username,
            String name
    ) {
        Map<String, Object> pair = getRefreshPair(refreshToken);
        String oldAccessToken = pair == null ? null : asString(pair.get("accessToken"));
        String sessionId = pair == null ? null : asString(pair.get(KEY_SESSION_ID));
        if (!StringUtils.hasText(sessionId)) {
            sessionId = UUID.randomUUID().toString();
        }
        String ip = pair == null ? "" : asString(pair.get(KEY_IP));
        String userAgent = pair == null ? "" : asString(pair.get(KEY_USER_AGENT));
        String loginTime = pair == null ? null : asString(pair.get(KEY_LOGIN_TIME));
        String now = currentSessionTime().toString();
        if (!StringUtils.hasText(loginTime)) {
            loginTime = now;
        }

        if (StringUtils.hasText(oldAccessToken)) {
            SaSession oldTokenSession = StpUtil.stpLogic.getTokenSessionByToken(oldAccessToken, false);
            if (oldTokenSession != null) {
                oldTokenSession.set(KEY_ROTATED, Boolean.TRUE);
            }
            StpUtil.logoutByTokenValue(oldAccessToken);
        }

        SaLoginParameter loginParameter = new SaLoginParameter()
                .setRightNowCreateTokenSession(true);
        String newAccessToken = loginAndGetToken(userId, loginParameter);
        String browser = UserAgentParser.browser(userAgent);
        String os = UserAgentParser.os(userAgent);
        writeTokenSessionMetadata(
                newAccessToken, sessionId, refreshToken, username, name,
                ip, userAgent, browser, os, loginTime, now);

        long remainingTtl = SaTempUtil.getTimeout(refreshToken);
        if (remainingTtl > 0 || remainingTtl == -1) {
            saveRefreshPair(
                    refreshToken, newAccessToken, sessionId, userId, username, name,
                    ip, userAgent, loginTime, remainingTtl);
        }
        return new TokenPair(newAccessToken, refreshToken, sessionId);
    }

    /** 60 秒节流刷新在线会话的最后活跃时间；通过 {@code SaSession.update()} 保持原 TTL 不续期。 */
    public void touch(SaSession tokenSession) {
        if (tokenSession == null) {
            return;
        }
        long nowMillis = clock.millis();
        Long lastTouchAt = parseLong(tokenSession.get(KEY_LAST_TOUCH_AT));
        if (lastTouchAt != null && (nowMillis - lastTouchAt) < TOUCH_THROTTLE_MILLIS) {
            return;
        }
        Map<String, Object> dataMap = tokenSession.getDataMap();
        dataMap.put(KEY_LAST_ACTIVE, currentSessionTime().toString());
        dataMap.put(KEY_LAST_TOUCH_AT, nowMillis);
        tokenSession.update();
    }

    /** 枚举 Sa-Token 当前所有有效在线会话。 */
    public List<OnlineSession> listOnlineSessions() {
        String tokenPrefix = StpUtil.stpLogic.splicingKeyTokenValue("");
        List<String> keys = StpUtil.searchTokenValue("", 0, -1, false);
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        List<OnlineSession> sessions = new ArrayList<>();
        for (String key : keys) {
            String accessToken = extractToken(key, tokenPrefix);
            if (!StringUtils.hasText(accessToken)) {
                continue;
            }
            Object loginId = StpUtil.getLoginIdByToken(accessToken);
            Long userId = parseLong(loginId);
            if (userId == null) {
                continue;
            }
            SaSession tokenSession = StpUtil.stpLogic.getTokenSessionByToken(accessToken, false);
            if (tokenSession == null) {
                continue;
            }
            String sessionId = tokenSession.getString(KEY_SESSION_ID);
            if (!StringUtils.hasText(sessionId)) {
                sessionId = accessToken;
            }
            String userAgent = tokenSession.getString(KEY_USER_AGENT);
            String browser = tokenSession.getString(KEY_BROWSER);
            if (!StringUtils.hasText(browser)) {
                browser = UserAgentParser.browser(userAgent);
            }
            String os = tokenSession.getString(KEY_OS);
            if (!StringUtils.hasText(os)) {
                os = UserAgentParser.os(userAgent);
            }
            sessions.add(new OnlineSession(
                    sessionId,
                    userId,
                    tokenSession.getString(KEY_USERNAME),
                    tokenSession.getString(KEY_NAME),
                    SessionTime.parse(tokenSession.getString(KEY_LOGIN_TIME)),
                    tokenSession.getString(KEY_IP),
                    browser,
                    os,
                    SessionTime.parse(tokenSession.getString(KEY_LAST_ACTIVE))));
        }
        return sessions;
    }

    /** 按会话标识强退单端会话并同步删除配对 Refresh Token。 */
    public boolean forceLogout(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return false;
        }
        String tokenPrefix = StpUtil.stpLogic.splicingKeyTokenValue("");
        List<String> keys = StpUtil.searchTokenValue("", 0, -1, false);
        if (keys == null || keys.isEmpty()) {
            return false;
        }
        for (String key : keys) {
            String accessToken = extractToken(key, tokenPrefix);
            if (!StringUtils.hasText(accessToken) || StpUtil.getLoginIdByToken(accessToken) == null) {
                continue;
            }
            SaSession tokenSession = StpUtil.stpLogic.getTokenSessionByToken(accessToken, false);
            if (tokenSession != null && sessionId.equals(tokenSession.getString(KEY_SESSION_ID))) {
                String refreshToken = tokenSession.getString(KEY_REFRESH_TOKEN);
                StpUtil.kickoutByTokenValue(accessToken);
                if (StringUtils.hasText(refreshToken)) {
                    deleteRefreshToken(refreshToken);
                }
                return true;
            }
        }
        return false;
    }

    public void logout(String accessToken, String refreshToken) {
        Set<String> accessTokens = new LinkedHashSet<>();
        Set<String> refreshTokens = new LinkedHashSet<>();

        if (StringUtils.hasText(accessToken)) {
            String trimmedAccess = accessToken.trim();
            accessTokens.add(trimmedAccess);
            SaSession ts = StpUtil.stpLogic.getTokenSessionByToken(trimmedAccess, false);
            if (ts != null) {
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
                String pairedAccess = asString(pair.get("accessToken"));
                if (StringUtils.hasText(pairedAccess)) {
                    accessTokens.add(pairedAccess);
                }
            }
        }

        for (String token : accessTokens) {
            if (StpUtil.getLoginIdByToken(token) != null) {
                StpUtil.logoutByTokenValue(token);
            }
        }
        for (String rt : refreshTokens) {
            deleteRefreshToken(rt);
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
                deleteRefreshToken(rt);
            }
        }
    }

    public void disableUser(Long userId) {
        disableUser(userId, -1L);
    }

    public void disableUser(Long userId, long seconds) {
        if (userId != null && (seconds > 0 || seconds == -1L)) {
            StpUtil.disable(userId, seconds);
        }
    }

    public void enableUser(Long userId) {
        if (userId != null) {
            StpUtil.untieDisable(userId);
        }
    }

    public static String normalizeSafeService(String service) {
        return StringUtils.hasText(service) ? service.trim() : DEFAULT_SAFE_SERVICE;
    }

    public String openSafe(String service, long timeoutSeconds) {
        String resolvedService = normalizeSafeService(service);
        long resolvedTimeout = timeoutSeconds > 0 ? timeoutSeconds : DEFAULT_SAFE_TIMEOUT_SECONDS;
        StpUtil.openSafe(resolvedService, resolvedTimeout);
        return resolvedService;
    }

    public boolean isSafe(String service) {
        return StpUtil.isSafe(normalizeSafeService(service));
    }

    public void checkSafe(String service) {
        StpUtil.checkSafe(normalizeSafeService(service));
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
                .setRightNowCreateTokenSession(true);
        String accessToken = StpUtil.stpLogic.createLoginSession(userId, loginParameter);
        String now = currentSessionTime().toString();
        writeTokenSessionMetadata(
                accessToken, sessionId, null, username, name,
                "", "", "Unknown", "Unknown", now, now);
        return accessToken;
    }

    public static String refreshPairKey(String refreshToken) {
        return REFRESH_PAIR_PREFIX + refreshToken;
    }

    private SessionTime currentSessionTime() {
        return new SessionTime(LocalDateTime.now(clock));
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
            String browser,
            String os,
            String loginTime,
            String lastActive
    ) {
        SaSession tokenSession = StpUtil.getTokenSessionByToken(accessToken);
        Map<String, Object> dataMap = tokenSession.getDataMap();
        dataMap.put(KEY_SESSION_ID, sessionId);
        if (StringUtils.hasText(refreshToken)) {
            dataMap.put(KEY_REFRESH_TOKEN, refreshToken);
        }
        if (username != null) {
            dataMap.put(KEY_USERNAME, username);
        }
        if (name != null) {
            dataMap.put(KEY_NAME, name);
        }
        if (ip != null) {
            dataMap.put(KEY_IP, ip);
        }
        dataMap.put(KEY_USER_AGENT, userAgent == null ? "" : userAgent);
        dataMap.put(KEY_BROWSER, browser == null ? "Unknown" : browser);
        dataMap.put(KEY_OS, os == null ? "Unknown" : os);
        dataMap.put(KEY_LOGIN_TIME, loginTime);
        dataMap.put(KEY_LAST_ACTIVE, lastActive);
        tokenSession.update();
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
            String loginTime,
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
        pair.put(KEY_LOGIN_TIME, loginTime);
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

    private static String extractToken(String key, String prefix) {
        if (!StringUtils.hasText(key)) {
            return null;
        }
        return key.startsWith(prefix) ? key.substring(prefix.length()) : key;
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
}
