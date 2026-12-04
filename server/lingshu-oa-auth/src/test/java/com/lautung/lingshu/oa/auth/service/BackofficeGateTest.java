package com.lautung.lingshu.oa.auth.service;

import com.lautung.lingshu.oa.auth.grant.BackofficeGrant;
import com.lautung.lingshu.oa.auth.grant.BackofficeGrant.Snapshot;
import com.lautung.lingshu.oa.security.authz.BackofficeAccessChecker;
import com.lautung.lingshu.oa.security.custom.LoginUserInfoHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BackofficeGateTest {

    private BackofficeGrant backofficeGrant;

    private BackofficeGate gate;

    @BeforeEach
    void setUp() {
        backofficeGrant = mock(BackofficeGrant.class);
        gate = new BackofficeGate(backofficeGrant);
        LoginUserInfoHelper.setUserId(7L);
    }

    @AfterEach
    void tearDown() {
        LoginUserInfoHelper.removeUserId();
    }

    @Test
    void implementsBackofficeAccessCheckerPort() {
        assertInstanceOf(BackofficeAccessChecker.class, gate);
    }

    @Test
    void deniesUnauthenticatedCallerWithoutQueryingGrants() {
        LoginUserInfoHelper.removeUserId();

        assertFalse(gate.isAllowed("/system/sysUser"));
        assertFalse(gate.isAllowedAny("/system/notice", "system:notice:add", "system:notice:edit"));
        verifyNoInteractions(backofficeGrant);
    }

    @Test
    void checksPageCoverageFirstThenAnyMatchingButtonInOneSnapshot() {
        when(backofficeGrant.snapshot(7L)).thenReturn(new Snapshot(
                List.of(),
                Set.of("/system/notice"),
                Set.of("system:notice:edit")));

        assertTrue(gate.isAllowedAny("/system/notice", "system:notice:add", "system:notice:edit"));
        assertFalse(gate.isAllowedAny("/system/notice", "system:notice:remove", "system:notice:publish"));
        assertFalse(gate.isAllowedAny("/system/sysUser", "system:notice:edit"));
        verify(backofficeGrant, times(3)).snapshot(7L);
    }

    @Test
    void treatsEmptyOrBlankPermissionListAsPageOnlyCheck() {
        when(backofficeGrant.snapshot(7L)).thenReturn(new Snapshot(
                List.of(),
                Set.of("/system/sysUser"),
                Set.of()));

        assertTrue(gate.isAllowedAny("/system/sysUser"));
        assertTrue(gate.isAllowedAny("/system/sysUser", "", " "));
    }
}
