package com.lautung.lingshu.oa.security.session;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.temp.SaTempUtil;
import com.lautung.lingshu.oa.security.revocation.TokenRevocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class TokenSessionServiceTest {

    private OnlineSessionRegistry onlineSessionRegistry;
    private TokenRevocation tokenRevocation;
    private TokenSessionService service;
    private List<SaTokenListener> previousListeners;

    @BeforeEach
    void setUp() {
        SaManager.setConfig(new SaTokenConfig()
                .setTokenName("token")
                .setIsConcurrent(true)
                .setIsShare(false)
                .setIsReadCookie(false)
                .setIsReadBody(false)
                .setIsReadHeader(true)
                .setTimeout(7200)
                .setIsPrint(false));
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
        previousListeners = new ArrayList<>(SaTokenEventCenter.getListenerList());
        SaTokenEventCenter.setListenerList(new ArrayList<>());

        onlineSessionRegistry = mock(OnlineSessionRegistry.class);
        tokenRevocation = mock(TokenRevocation.class);
        SaTokenEventCenter.registerListener(new SaTokenSessionListener(onlineSessionRegistry));
        service = new TokenSessionService(onlineSessionRegistry, tokenRevocation);
    }

    @AfterEach
    void tearDown() {
        SaTokenEventCenter.setListenerList(new ArrayList<>(previousListeners));
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
    }

    @Test
    void issueTokensRegistersOnlineSessionAndCreatesIndexedRefreshToken() {
        TokenSessionService.TokenPair pair = service.issueTokens(
                1L, "admin", "管理员", "203.0.113.10", "Chrome", 0L);

        assertNotNull(pair.token());
        assertNotNull(pair.refreshToken());
        assertNotNull(pair.sessionId());
        assertEquals("1", String.valueOf(StpUtil.getLoginIdByToken(pair.token())));
        assertEquals(1L, service.parseRefreshTokenUserId(pair.refreshToken()));
        assertTrue(SaTempUtil.getTempTokenList("1").contains(pair.refreshToken()));

        ArgumentCaptor<OnlineSessionLogin> loginCaptor = ArgumentCaptor.forClass(OnlineSessionLogin.class);
        verify(onlineSessionRegistry).register(loginCaptor.capture());
        assertEquals(pair.sessionId(), loginCaptor.getValue().sessionId());
        assertEquals(1L, loginCaptor.getValue().userId());
        assertEquals("admin", loginCaptor.getValue().username());
    }

    @Test
    void refreshReplacesAccessTokenWithoutRotatingRefreshTokenOrRemovingSession() {
        TokenSessionService.TokenPair pair = service.issueTokens(
                1L, "admin", "管理员", "203.0.113.10", "Chrome", 0L);

        TokenSessionService.TokenPair refreshed = service.refresh(
                pair.refreshToken(), 1L, "admin", "管理员", 0L);

        assertEquals(pair.refreshToken(), refreshed.refreshToken());
        assertEquals(pair.sessionId(), refreshed.sessionId());
        assertNotEquals(pair.token(), refreshed.token());
        assertNull(StpUtil.getLoginIdByToken(pair.token()));
        assertEquals("1", String.valueOf(StpUtil.getLoginIdByToken(refreshed.token())));
        assertEquals(1L, service.parseRefreshTokenUserId(pair.refreshToken()));
        verify(onlineSessionRegistry, never()).remove(pair.sessionId());
    }

    @Test
    void singleDeviceLogoutInvalidatesOnlyItsPairedTokens() {
        TokenSessionService.TokenPair first = service.issueTokens(
                1L, "admin", "管理员", "203.0.113.10", "Chrome", 0L);
        TokenSessionService.TokenPair second = service.issueTokens(
                1L, "admin", "管理员", "203.0.113.11", "Safari", 0L);

        service.logout(first.token(), null);

        assertNull(StpUtil.getLoginIdByToken(first.token()));
        assertNull(service.parseRefreshTokenUserId(first.refreshToken()));
        verify(onlineSessionRegistry).remove(first.sessionId());
        verify(tokenRevocation).revoke(first.sessionId());

        assertEquals("1", String.valueOf(StpUtil.getLoginIdByToken(second.token())));
        assertEquals(1L, service.parseRefreshTokenUserId(second.refreshToken()));
        verify(onlineSessionRegistry, never()).remove(second.sessionId());
    }

    @Test
    void invalidateAllForUserRevokesAllAccessAndRefreshTokens() {
        TokenSessionService.TokenPair first = service.issueTokens(
                1L, "admin", "管理员", "203.0.113.10", "Chrome", 0L);
        TokenSessionService.TokenPair second = service.issueTokens(
                1L, "admin", "管理员", "203.0.113.11", "Safari", 0L);
        TokenSessionService.TokenPair otherUser = service.issueTokens(
                2L, "user", "普通用户", "203.0.113.12", "Chrome", 0L);

        service.invalidateAllForUser(1L);

        assertNull(StpUtil.getLoginIdByToken(first.token()));
        assertNull(StpUtil.getLoginIdByToken(second.token()));
        assertNull(service.parseRefreshTokenUserId(first.refreshToken()));
        assertNull(service.parseRefreshTokenUserId(second.refreshToken()));

        assertEquals("2", String.valueOf(StpUtil.getLoginIdByToken(otherUser.token())));
        assertEquals(2L, service.parseRefreshTokenUserId(otherUser.refreshToken()));
    }

    @Test
    void disableAndEnableUserToggleSaTokenDisableState() {
        assertFalse(service.isDisabled(1L));

        service.disableUser(1L);
        assertTrue(service.isDisabled(1L));

        service.enableUser(1L);
        assertFalse(service.isDisabled(1L));
    }
}
