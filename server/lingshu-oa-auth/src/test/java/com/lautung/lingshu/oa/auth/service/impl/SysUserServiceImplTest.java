package com.lautung.lingshu.oa.auth.service.impl;

import com.lautung.lingshu.oa.auth.mapper.SysDeptMapper;
import com.lautung.lingshu.oa.auth.mapper.SysUserMapper;
import com.lautung.lingshu.oa.auth.service.SysPostService;
import com.lautung.lingshu.oa.auth.service.SysUserPostService;
import com.lautung.lingshu.oa.framework.config.exception.BusinessException;
import com.lautung.lingshu.oa.model.system.SysUser;
import com.lautung.lingshu.oa.security.custom.LoginUserInfoHelper;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户名唯一的 service 层语义（ADR 0042）：查重先行给出命名拒绝，并发漏网的
 * {@code DuplicateKeyException} 翻译成同一文案；删除让位随软删同事务发生。
 */
class SysUserServiceImplTest {

    private final SysUserMapper mapper = mock(SysUserMapper.class);
    private final SysUserServiceImpl service = new SysUserServiceImpl();

    @BeforeAll
    static void initTableMetadata() {
        // Lambda wrapper 需要 SysUser 的列元数据，纯单元测试里手工初始化（testing.md）。
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysUser.class);
    }

    @BeforeEach
    void injectMapper() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    @Test
    void rejectsADuplicateUsernameBeforeWriting() {
        when(mapper.selectCount(any())).thenReturn(1L);
        SysUser user = new SysUser();
        user.setUsername("zhangsan");

        BusinessException rejected = assertThrows(BusinessException.class, () -> service.save(user));

        assertEquals(201, rejected.getCode());
        assertEquals("用户名已存在", rejected.getMessage());
        verify(mapper, never()).insert(any(SysUser.class));
    }

    @Test
    void translatesADuplicateKeyOnInsertIntoTheNamedReject() {
        when(mapper.selectCount(any())).thenReturn(0L);
        when(mapper.insert(any(SysUser.class))).thenThrow(new DuplicateKeyException("uk_sys_user_username"));
        SysUser user = new SysUser();
        user.setUsername("zhangsan");

        BusinessException rejected = assertThrows(BusinessException.class, () -> service.save(user));

        assertEquals(201, rejected.getCode());
        assertEquals("用户名已存在", rejected.getMessage());
    }

    @Test
    void translatesADuplicateKeyOnUpdateIntoTheNamedReject() {
        when(mapper.selectCount(any())).thenReturn(0L);
        when(mapper.updateById(any(SysUser.class))).thenThrow(new DuplicateKeyException("uk_sys_user_username"));
        SysUser user = new SysUser();
        user.setId(7L);
        user.setUsername("zhangsan");

        BusinessException rejected = assertThrows(BusinessException.class, () -> service.updateById(user));

        assertEquals(201, rejected.getCode());
        assertEquals("用户名已存在", rejected.getMessage());
    }

    @Test
    void skipsTheUniquenessCheckWhenTheUpdateDoesNotRename() {
        when(mapper.updateById(any(SysUser.class))).thenReturn(1);
        SysUser user = new SysUser();
        user.setId(7L);

        service.updateById(user);

        verify(mapper, never()).selectCount(any());
    }

    @Test
    void freesTheUsernameBeforeTheSoftDelete() {
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.deleteById(anyLong())).thenReturn(1);

        assertTrue(service.removeById(7L));

        // 先让位（置空用户名的 UPDATE）再软删，两步同事务由 @Transactional 保证。
        verify(mapper).update(isNull(), any());
        verify(mapper).deleteById(7L);
    }

    @Test
    void changePasswordInvalidatesAllTokensForUser() {
        TokenSessionService tokenSessionService = mock(TokenSessionService.class);
        ReflectionTestUtils.setField(service, "tokenSessionService", tokenSessionService);

        service.changePassword(7L, "$2a$10$hash");

        verify(mapper).changePassword(7L, "$2a$10$hash");
        verify(tokenSessionService).invalidateAllForUser(7L);
    }

    @Test
    void removeByIdInvalidatesAllTokensWhenUserIsSoftDeleted() {
        TokenSessionService tokenSessionService = mock(TokenSessionService.class);
        ReflectionTestUtils.setField(service, "tokenSessionService", tokenSessionService);
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.deleteById(7L)).thenReturn(1);

        assertTrue(service.removeById(7L));
        verify(tokenSessionService).invalidateAllForUser(7L);

        when(mapper.deleteById(8L)).thenReturn(0);
        assertFalse(service.removeById(8L));
        verify(tokenSessionService, never()).invalidateAllForUser(8L);
    }

    @Test
    void removeByIdsInvalidatesAllTokensWhenUsersAreSoftDeleted() {
        TokenSessionService tokenSessionService = mock(TokenSessionService.class);
        ReflectionTestUtils.setField(service, "tokenSessionService", tokenSessionService);
        when(mapper.update(isNull(), any())).thenReturn(2);
        when(mapper.deleteByIds(anyCollection())).thenReturn(2);

        assertTrue(service.removeByIds(List.of(7L, 8L)));

        verify(mapper).update(isNull(), any());
        verify(mapper).deleteByIds(anyCollection());
        verify(tokenSessionService).invalidateAllForUser(7L);
        verify(tokenSessionService).invalidateAllForUser(8L);
    }

    @Test
    void updateStatusSyncsSaTokenDisableStateAndInvalidatesBeforeReEnable() {
        TokenSessionService tokenSessionService = mock(TokenSessionService.class);
        ReflectionTestUtils.setField(service, "tokenSessionService", tokenSessionService);
        SysUser user = new SysUser();
        user.setId(7L);
        when(mapper.selectById(7L)).thenReturn(user);

        service.updateStatus(7L, 0);
        service.updateStatus(7L, 1);

        InOrder order = inOrder(tokenSessionService);
        order.verify(tokenSessionService).disableUser(7L);
        order.verify(tokenSessionService).invalidateAllForUser(7L);
        order.verify(tokenSessionService).enableUser(7L);
    }

    @Test
    void updateUserSyncsDisableAndReEnableWithoutInvalidatingAlreadyEnabledUser() {
        TokenSessionService tokenSessionService = mock(TokenSessionService.class);
        SysPostService sysPostService = mock(SysPostService.class);
        SysUserPostService sysUserPostService = mock(SysUserPostService.class);
        SysDeptMapper sysDeptMapper = mock(SysDeptMapper.class);
        ReflectionTestUtils.setField(service, "tokenSessionService", tokenSessionService);
        ReflectionTestUtils.setField(service, "sysPostService", sysPostService);
        ReflectionTestUtils.setField(service, "sysUserPostService", sysUserPostService);
        ReflectionTestUtils.setField(service, "sysDeptMapper", sysDeptMapper);

        SysUser enabledExisting = new SysUser();
        enabledExisting.setId(7L);
        enabledExisting.setStatus(1);
        when(mapper.selectById(7L)).thenReturn(enabledExisting);
        when(mapper.updateById(any(SysUser.class))).thenReturn(1);

        SysUser keepEnabled = new SysUser();
        keepEnabled.setId(7L);
        keepEnabled.setStatus(1);
        service.updateUser(keepEnabled, null, null);
        verify(tokenSessionService, never()).invalidateAllForUser(7L);
        verify(tokenSessionService, never()).disableUser(7L);

        SysUser disableUpdate = new SysUser();
        disableUpdate.setId(7L);
        disableUpdate.setStatus(0);
        service.updateUser(disableUpdate, null, null);
        verify(tokenSessionService).disableUser(7L);

        SysUser disabledExisting = new SysUser();
        disabledExisting.setId(7L);
        disabledExisting.setStatus(0);
        when(mapper.selectById(7L)).thenReturn(disabledExisting);
        SysUser reEnableUpdate = new SysUser();
        reEnableUpdate.setId(7L);
        reEnableUpdate.setStatus(1);
        service.updateUser(reEnableUpdate, null, null);
        InOrder order = inOrder(tokenSessionService);
        order.verify(tokenSessionService).invalidateAllForUser(7L);
        order.verify(tokenSessionService).enableUser(7L);
    }

    @Test
    void banAndUnbanDelegateToTokenSessionServiceAndRejectSelfOrMissingUser() {
        TokenSessionService tokenSessionService = mock(TokenSessionService.class);
        ReflectionTestUtils.setField(service, "tokenSessionService", tokenSessionService);
        LoginUserInfoHelper.setUserId(1L);
        try {
            BusinessException selfBan = assertThrows(BusinessException.class, () -> service.banUser(1L, 600L));
            assertEquals(201, selfBan.getCode());
            assertEquals("不能封禁当前登录用户", selfBan.getMessage());

            when(mapper.selectById(99L)).thenReturn(null);
            BusinessException missingBan = assertThrows(BusinessException.class, () -> service.banUser(99L, 600L));
            assertEquals(201, missingBan.getCode());
            assertEquals("用户不存在", missingBan.getMessage());

            SysUser target = new SysUser();
            target.setId(7L);
            when(mapper.selectById(7L)).thenReturn(target);
            service.banUser(7L, 600L);
            verify(tokenSessionService).disableUser(7L, 600L);

            service.unbanUser(7L);
            verify(tokenSessionService).enableUser(7L);
        } finally {
            LoginUserInfoHelper.clear();
        }
    }
}
