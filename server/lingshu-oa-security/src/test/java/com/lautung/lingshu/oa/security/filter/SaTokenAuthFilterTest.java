package com.lautung.lingshu.oa.security.filter;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.filter.SaTokenContextFilterForJakartaServlet;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.strategy.SaStrategy;
import cn.dev33.satoken.servlet.model.SaRequestForServlet;
import cn.dev33.satoken.servlet.model.SaResponseForServlet;
import cn.dev33.satoken.servlet.model.SaStorageForServlet;
import com.lautung.lingshu.oa.security.custom.LoginUserInfoHelper;
import com.lautung.lingshu.oa.security.revocation.TokenRevocation;
import com.lautung.lingshu.oa.security.session.OnlineSessionRegistry;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SaTokenAuthFilterTest {

    private OnlineSessionRegistry onlineSessionRegistry;
    private TokenRevocation tokenRevocation;
    private TokenSessionService tokenSessionService;
    private SaTokenAuthFilter authFilter;
    private SaTokenContextFilterForJakartaServlet contextFilter;
    private List<SaTokenListener> previousListeners;

    @BeforeEach
    void setUp() {
        SaStrategy.instance.createSaRequest = req -> new SaRequestForServlet((HttpServletRequest) req);
        SaStrategy.instance.createSaResponse = res -> new SaResponseForServlet((HttpServletResponse) res);
        SaStrategy.instance.createSaStorage = req -> new SaStorageForServlet((HttpServletRequest) req);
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
        tokenSessionService = new TokenSessionService(onlineSessionRegistry, tokenRevocation);
        authFilter = new SaTokenAuthFilter(tokenRevocation, onlineSessionRegistry);
        contextFilter = new SaTokenContextFilterForJakartaServlet();
    }

    @AfterEach
    void tearDown() {
        SaTokenEventCenter.setListenerList(new ArrayList<>(previousListeners));
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
    }

    @Test
    void anonymousWrongMethodOnLoginIsRejectedWith401AndCode208() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/system/index/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean reachedChain = new AtomicBoolean(false);

        runThroughFilters(request, response, (req, res) -> reachedChain.set(true));

        assertFalse(reachedChain.get());
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":208"));
    }

    @Test
    void validTokenBindsRequestContextAndTouchesSession() throws Exception {
        TokenSessionService.TokenPair pair = tokenSessionService.issueTokens(
                7L, "alice", "爱丽丝", "203.0.113.10", "Chrome", 0L);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/system/index/info");
        request.addHeader("token", pair.token());
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicLong capturedUserId = new AtomicLong();
        AtomicReference<String> capturedUsername = new AtomicReference<>();
        AtomicReference<String> capturedSessionId = new AtomicReference<>();

        runThroughFilters(request, response, (req, res) -> {
            capturedUserId.set(LoginUserInfoHelper.getUserId());
            capturedUsername.set(LoginUserInfoHelper.getUsername());
            capturedSessionId.set(LoginUserInfoHelper.getSessionId());
        });

        assertEquals(200, response.getStatus());
        assertEquals(7L, capturedUserId.get());
        assertEquals("alice", capturedUsername.get());
        assertEquals(pair.sessionId(), capturedSessionId.get());
        verify(onlineSessionRegistry).touch(pair.sessionId());
    }

    @Test
    void disabledUserTokenIsRejectedWith401AndCode209() throws Exception {
        TokenSessionService.TokenPair pair = tokenSessionService.issueTokens(
                7L, "alice", "爱丽丝", "203.0.113.10", "Chrome", 0L);
        tokenSessionService.disableUser(7L);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/system/index/info");
        request.addHeader("token", pair.token());
        MockHttpServletResponse response = new MockHttpServletResponse();

        runThroughFilters(request, response, new MockFilterChain());

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":209"));
    }

    @Test
    void revokedSessionIdIsRejectedWith401AndCode208() throws Exception {
        TokenSessionService.TokenPair pair = tokenSessionService.issueTokens(
                7L, "alice", "爱丽丝", "203.0.113.10", "Chrome", 0L);
        when(tokenRevocation.isRevoked(pair.sessionId())).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/system/index/info");
        request.addHeader("token", pair.token());
        MockHttpServletResponse response = new MockHttpServletResponse();

        runThroughFilters(request, response, new MockFilterChain());

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":208"));
    }

    private void runThroughFilters(
            MockHttpServletRequest request,
            MockHttpServletResponse response,
            FilterChain targetChain
    ) throws Exception {
        contextFilter.doFilter(request, response, (req, res) -> authFilter.doFilter(req, res, targetChain));
    }
}
