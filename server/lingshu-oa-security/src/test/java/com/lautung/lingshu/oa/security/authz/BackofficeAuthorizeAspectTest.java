package com.lautung.lingshu.oa.security.authz;

import com.lautung.lingshu.oa.common.exception.BackofficeAccessDeniedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class BackofficeAuthorizeAspectTest {

    private BackofficeAccessChecker accessChecker;

    private BackofficeAuthorizeAspect aspect;

    @BeforeEach
    void setUp() {
        accessChecker = mock(BackofficeAccessChecker.class);
        aspect = new BackofficeAuthorizeAspect(accessChecker);
    }

    @Test
    void allowsAndDeniesPageOnlyRoute() throws NoSuchMethodException {
        BackofficeCheck annotation = SampleRoutes.class.getDeclaredMethod("readUsers")
                .getAnnotation(BackofficeCheck.class);
        when(accessChecker.isAllowed("/system/sysUser")).thenReturn(true, false);

        assertDoesNotThrow(() -> aspect.checkAccess(annotation));
        assertThrows(BackofficeAccessDeniedException.class, () -> aspect.checkAccess(annotation));
        verify(accessChecker, org.mockito.Mockito.times(2)).isAllowed("/system/sysUser");
        verifyNoMoreInteractions(accessChecker);
    }

    @Test
    void checksSinglePermissionWhenDeclared() throws NoSuchMethodException {
        BackofficeCheck annotation = SampleRoutes.class.getDeclaredMethod("addUser")
                .getAnnotation(BackofficeCheck.class);
        when(accessChecker.isAllowed("/system/sysUser", "system:user:add")).thenReturn(false, true);

        assertThrows(BackofficeAccessDeniedException.class, () -> aspect.checkAccess(annotation));
        assertDoesNotThrow(() -> aspect.checkAccess(annotation));
        verify(accessChecker, org.mockito.Mockito.times(2)).isAllowed("/system/sysUser", "system:user:add");
        verifyNoMoreInteractions(accessChecker);
    }

    @Test
    void allowsWhenAnyDeclaredPermissionMatchesAndDeniesWhenNoneMatches() throws NoSuchMethodException {
        BackofficeCheck annotation = SampleRoutes.class.getDeclaredMethod("uploadNotice")
                .getAnnotation(BackofficeCheck.class);
        when(accessChecker.isAllowedAny("/system/notice", "system:notice:add", "system:notice:edit"))
                .thenCallRealMethod();
        when(accessChecker.isAllowed("/system/notice", "system:notice:add")).thenReturn(false);
        when(accessChecker.isAllowed("/system/notice", "system:notice:edit")).thenReturn(true, false);

        assertDoesNotThrow(() -> aspect.checkAccess(annotation));
        assertThrows(BackofficeAccessDeniedException.class, () -> aspect.checkAccess(annotation));
    }

    @Test
    void ignoresBlankPermissionsAndFallsBackToPageCheck() throws NoSuchMethodException {
        BackofficeCheck annotation = SampleRoutes.class.getDeclaredMethod("blankPermissions")
                .getAnnotation(BackofficeCheck.class);
        when(accessChecker.isAllowed("/system/sysUser")).thenReturn(false);

        assertThrows(BackofficeAccessDeniedException.class, () -> aspect.checkAccess(annotation));
        verify(accessChecker).isAllowed("/system/sysUser");
        verifyNoMoreInteractions(accessChecker);
    }

    @Test
    void pinsOrderConstantMatchingPreAuthorizePrecedence() {
        assertEquals(200, BackofficeAuthorizeAspect.ORDER);
        assertEquals(BackofficeAuthorizeAspect.ORDER,
                BackofficeAuthorizeAspect.class.getAnnotation(Order.class).value());
    }

    static class SampleRoutes {

        @BackofficeCheck("/system/sysUser")
        public void readUsers() {
        }

        @BackofficeCheck(value = "/system/sysUser", permission = "system:user:add")
        public void addUser() {
        }

        @BackofficeCheck(value = "/system/notice", permission = {"system:notice:add", "system:notice:edit"})
        public void uploadNotice() {
        }

        @BackofficeCheck(value = "/system/sysUser", permission = {"", "  "})
        public void blankPermissions() {
        }
    }
}
