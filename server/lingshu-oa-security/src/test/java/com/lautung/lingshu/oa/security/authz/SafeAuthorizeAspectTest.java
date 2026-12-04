package com.lautung.lingshu.oa.security.authz;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.exception.NotSafeException;
import cn.dev33.satoken.filter.SaTokenContextFilterForJakartaServlet;
import cn.dev33.satoken.servlet.model.SaRequestForServlet;
import cn.dev33.satoken.servlet.model.SaResponseForServlet;
import cn.dev33.satoken.servlet.model.SaStorageForServlet;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.strategy.SaStrategy;
import com.lautung.lingshu.oa.common.result.AuthFailureSemantics;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SafeAuthorizeAspectTest {

    private SafeAuthorizeAspect aspect;
    private SaTokenContextFilterForJakartaServlet contextFilter;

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
        aspect = new SafeAuthorizeAspect();
        contextFilter = new SaTokenContextFilterForJakartaServlet();
    }

    @AfterEach
    void tearDown() {
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
    }

    @Test
    void runsStrictlyAfterBackofficeAuthorizeAspect() {
        assertEquals(210, SafeAuthorizeAspect.ORDER);
        assertTrue(SafeAuthorizeAspect.ORDER > BackofficeAuthorizeAspect.ORDER);
        assertEquals(SafeAuthorizeAspect.ORDER, SafeAuthorizeAspect.class.getAnnotation(Order.class).value());
    }

    @Test
    void rejectsUntilOpenSafeIsCalledForMatchingService() throws Exception {
        String token = StpUtil.stpLogic.createLoginSession(1L);
        SafeCheck defaultSafe = SampleEndpoints.class.getDeclaredMethod("defaultSafe").getAnnotation(SafeCheck.class);
        SafeCheck customSafe = SampleEndpoints.class.getDeclaredMethod("customSafe").getAnnotation(SafeCheck.class);

        withRequestContext(token, () -> {
            NotSafeException ex = assertThrows(NotSafeException.class, () -> aspect.checkSafe(defaultSafe));
            assertEquals(AuthFailureSemantics.DEFAULT_SAFE_SERVICE, ex.getService());

            StpUtil.openSafe(AuthFailureSemantics.DEFAULT_SAFE_SERVICE, TokenSessionService.DEFAULT_SAFE_TIMEOUT_SECONDS);
            assertDoesNotThrow(() -> aspect.checkSafe(defaultSafe));

            NotSafeException customEx = assertThrows(NotSafeException.class, () -> aspect.checkSafe(customSafe));
            assertEquals("resetPwd", customEx.getService());

            StpUtil.openSafe("resetPwd", 60L);
            assertDoesNotThrow(() -> aspect.checkSafe(customSafe));
        });
    }

    private void withRequestContext(String token, Runnable action) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/test/safe");
        request.addHeader("token", token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        contextFilter.doFilter(request, response, (req, res) -> {
            try {
                action.run();
            } catch (Throwable t) {
                thrown.set(t);
            }
        });
        if (thrown.get() != null) {
            if (thrown.get() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new RuntimeException(thrown.get());
        }
    }

    static class SampleEndpoints {

        @SafeCheck
        public void defaultSafe() {
        }

        @SafeCheck("resetPwd")
        public void customSafe() {
        }
    }
}
