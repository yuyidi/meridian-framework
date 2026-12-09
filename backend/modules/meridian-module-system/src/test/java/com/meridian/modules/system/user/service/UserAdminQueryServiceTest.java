package com.meridian.modules.system.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageRequest;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.dto.UserRolesResponse;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import com.meridian.platform.core.result.PageResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAdminQueryServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long TARGET_USER_ID = 60L;

    private UserAdminValidator validator;
    private UserAdminAssembler assembler;
    private SysUserMapper userMapper;
    private SysUserRoleMapper userRoleMapper;
    private UserAdminQueryService queryService;

    @BeforeEach
    void setUp() {
        validator = Mockito.mock(UserAdminValidator.class);
        assembler = Mockito.mock(UserAdminAssembler.class);
        userMapper = Mockito.mock(SysUserMapper.class);
        userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
        queryService = new UserAdminQueryService(validator, assembler, userMapper, userRoleMapper);
    }

    @Test
    void pageUsesCurrentScopeNormalizedKeywordAndAssembler() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = user(TARGET_USER_ID);
        Page<SysUserEntity> mapperResult = new Page<>(3L, 2L, 5L);
        mapperResult.setRecords(List.of(user));
        UserPageResponse mappedResponse = new UserPageResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                1,
                LocalDateTime.of(2026, 11, 23, 9, 30)
        );
        when(validator.currentDataScope()).thenReturn(scope);
        when(userMapper.selectAdministrationUsers(any(), eq("alice"), eq(1), same(scope)))
                .thenReturn(mapperResult);
        when(assembler.toPageResponse(user)).thenReturn(mappedResponse);

        PageResult<UserPageResponse> result = queryService.pageUsers(
                new UserPageRequest("  alice  ", 1, 3L, 2L)
        );

        assertThat(result.getRecords()).containsExactly(mappedResponse);
        assertThat(result.getTotal()).isEqualTo(5L);
        assertThat(result.getPage()).isEqualTo(3);
        assertThat(result.getSize()).isEqualTo(2);
        verify(userMapper).selectAdministrationUsers(any(), eq("alice"), eq(1), same(scope));
    }

    @Test
    void detailValidatesScopeBeforeMappingTheExistingUser() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = user(TARGET_USER_ID);
        UserDetailResponse response = new UserDetailResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                "Operations",
                1,
                List.of("2"),
                List.of("Operator"),
                null,
                LocalDateTime.of(2026, 11, 23, 9, 30),
                "Detail"
        );
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(TARGET_USER_ID)).thenReturn(user);
        when(assembler.toDetailResponse(user)).thenReturn(response);

        UserDetailResponse actual = queryService.detail(TARGET_USER_ID);

        assertThat(actual).isEqualTo(response);
        InOrder order = inOrder(validator, assembler);
        order.verify(validator).currentDataScope();
        order.verify(validator).requireExistingUser(TARGET_USER_ID);
        order.verify(validator).requireUserInScope(scope, user);
        order.verify(assembler).toDetailResponse(user);
    }

    @Test
    void getRolesValidatesActiveTargetBeforeReadingRoleLinks() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = user(TARGET_USER_ID);
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireActiveUser(TARGET_USER_ID)).thenReturn(user);
        when(userRoleMapper.selectRoleIdsByUserId(TARGET_USER_ID)).thenReturn(List.of(2L, 3L));

        UserRolesResponse response = queryService.getUserRoles(TARGET_USER_ID);

        assertThat(response).isEqualTo(new UserRolesResponse("60", List.of("2", "3")));
        InOrder order = inOrder(validator, userRoleMapper);
        order.verify(validator).requireActiveUser(TARGET_USER_ID);
        order.verify(validator).requireUserInScope(scope, user);
        order.verify(userRoleMapper).selectRoleIdsByUserId(TARGET_USER_ID);
    }

    private SysUserEntity user(Long id) {
        SysUserEntity user = new SysUserEntity();
        user.setId(id);
        user.setUsername("alice");
        user.setNickname("Alice");
        user.setEmail("alice@example.com");
        user.setPhone("13800000000");
        user.setOrgId(7L);
        user.setStatus(1);
        user.setDeleted(0);
        user.setCreatedAt(LocalDateTime.of(2026, 11, 23, 9, 30));
        return user;
    }
}
