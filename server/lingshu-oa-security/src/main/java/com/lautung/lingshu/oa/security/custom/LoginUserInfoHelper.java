package com.lautung.lingshu.oa.security.custom;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.stp.StpUtil;

public class LoginUserInfoHelper {

    private static final String STORAGE_USER_ID = "lingshu.oa.userId";
    private static final String STORAGE_USERNAME = "lingshu.oa.username";
    private static final String STORAGE_SESSION_ID = "lingshu.oa.sessionId";

    private static final ThreadLocal<Long> userId = new ThreadLocal<>();
    private static final ThreadLocal<String> username = new ThreadLocal<>();
    private static final ThreadLocal<String> sessionId = new ThreadLocal<>();

    public static void bindRequestContext(Long currentUserId, String currentUsername, String currentSessionId) {
        if (!SaHolder.getContext().isValid()) {
            return;
        }
        if (currentUserId != null) {
            SaHolder.getStorage().set(STORAGE_USER_ID, currentUserId);
        }
        if (currentUsername != null) {
            SaHolder.getStorage().set(STORAGE_USERNAME, currentUsername);
        }
        if (currentSessionId != null) {
            SaHolder.getStorage().set(STORAGE_SESSION_ID, currentSessionId);
        }
    }

    public static void setUserId(Long _userId) {
        userId.set(_userId);
    }

    public static Long getUserId() {
        Long local = userId.get();
        if (local != null) {
            return local;
        }
        if (SaHolder.getContext().isValid()) {
            Object stored = SaHolder.getStorage().get(STORAGE_USER_ID);
            if (stored != null) {
                return parseLong(stored);
            }
            Object loginId = StpUtil.getLoginIdDefaultNull();
            if (loginId != null) {
                return parseLong(loginId);
            }
        }
        return null;
    }

    public static void removeUserId() {
        userId.remove();
    }

    public static void setUsername(String _username) {
        username.set(_username);
    }

    public static String getUsername() {
        String local = username.get();
        if (local != null) {
            return local;
        }
        if (SaHolder.getContext().isValid()) {
            Object stored = SaHolder.getStorage().get(STORAGE_USERNAME);
            if (stored != null) {
                return String.valueOf(stored);
            }
        }
        return null;
    }

    public static void removeUsername() {
        username.remove();
    }

    /** 当前请求的会话 id（ADR 0060）：/info 与在线用户列表的「当前会话」标记都读它。 */
    public static void setSessionId(String _sessionId) {
        sessionId.set(_sessionId);
    }

    public static String getSessionId() {
        String local = sessionId.get();
        if (local != null) {
            return local;
        }
        if (SaHolder.getContext().isValid()) {
            Object stored = SaHolder.getStorage().get(STORAGE_SESSION_ID);
            if (stored != null) {
                return String.valueOf(stored);
            }
        }
        return null;
    }

    public static void removeSessionId() {
        sessionId.remove();
    }

    private static Long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
