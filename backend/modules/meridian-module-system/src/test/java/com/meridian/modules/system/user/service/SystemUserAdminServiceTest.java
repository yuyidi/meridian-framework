package com.meridian.modules.system.user.service;
import com.meridian.modules.system.datascope.service.DataScopeGuard;
import com.meridian.modules.system.datascope.service.DataScopeResolver;
import com.meridian.modules.system.shared.service.SystemPermissionService;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.user.dto.UserCreateRequest;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageRequest;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.dto.UserResetPasswordRequest;
import com.meridian.modules.system.user.dto.UserRoleAssignRequest;
import com.meridian.modules.system.user.dto.UserRolesResponse;
import com.meridian.modules.system.user.dto.UserStatusRequest;
import com.meridian.modules.system.user.dto.UserUpdateRequest;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.user.web.UserAdminController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.when;

class SystemUserAdminServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long TARGET_USER_ID = 60L;
    private static final String BUILT_IN_ADMIN_USERNAME = "admin";
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 23, 9, 30);

    private SysUserMapper userMapper;
    private SysRoleMapper roleMapper;
    private SysUserRoleMapper userRoleMapper;
    private SysOrgMapper orgMapper;
    private ProfileRefreshTokenMapper refreshTokenMapper;
    private SystemPermissionService permissionService;
    private DataScopeResolver dataScopeResolver;
    private PasswordEncoder passwordEncoder;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private UserAdminValidator validator;
    private UserAdminAssembler assembler;
    private UserAdminQueryService queryService;
    private UserAdminCommandService commandService;
    private UserRoleAssignmentService assignmentService;

    @BeforeEach
    void setUp() {
        userMapper = Mockito.mock(SysUserMapper.class);
        roleMapper = Mockito.mock(SysRoleMapper.class);
        userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
        orgMapper = Mockito.mock(SysOrgMapper.class);
        refreshTokenMapper = Mockito.mock(ProfileRefreshTokenMapper.class);
        permissionService = Mockito.mock(SystemPermissionService.class);
        dataScopeResolver = Mockito.mock(DataScopeResolver.class);
        passwordEncoder = new BCryptPasswordEncoder();
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        validator = new UserAdminValidator(
                userMapper,
                roleMapper,
                orgMapper,
                dataScopeResolver,
                new DataScopeGuard(),
                permissionService,
                BUILT_IN_ADMIN_USERNAME
        );
        assembler = new UserAdminAssembler(userRoleMapper, roleMapper, orgMapper);
        queryService = new UserAdminQueryService(validator, assembler, userMapper, userRoleMapper);
        assignmentService = new UserRoleAssignmentService(
                validator,
                permissionService,
                userRoleMapper,
                transactionTemplate
        );
        commandService = new UserAdminCommandService(
                validator,
                assembler,
                assignmentService,
                userMapper,
                userRoleMapper,
                permissionService,
                passwordEncoder,
                transactionTemplate,
                refreshTokenMapper
        );
        currentUser(CURRENT_USER_ID);
        when(dataScopeResolver.resolve(anyLong())).thenAnswer(invocation ->
                new DataScopeContext(invocation.getArgument(0), 7L, "/root", DataScope.ALL));
        when(permissionService.loadPermissions(anyLong()))
                .thenReturn(Set.of("system:user:assign-role"));
        when(userRoleMapper.selectRoleIdsByUserId(anyLong())).thenReturn(List.of(2L));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void userPageMapsIdsToStringsAndPassesKeywordAndStatusFilters() {
        Page<SysUserEntity> mapperPage = new Page<>(3L, 2L);
        mapperPage.setRecords(List.of(user(TARGET_USER_ID, "alice", "Alice", 1)));
        mapperPage.setTotal(11);
        when(userMapper.selectAdministrationUsers(any(), eq("alice"), eq(0), any())).thenReturn(mapperPage);

        PageResult<UserPageResponse> result = queryService.pageUsers(
                new UserPageRequest("  alice  ", 0, 3L, 2L));

        assertThat(result.getPage()).isEqualTo(3);
        assertThat(result.getSize()).isEqualTo(2);
        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getRecords()).singleElement().isEqualTo(new UserPageResponse(
                "60", "alice", "Alice", "a***@example.com", "138****0000", "7", 1, CREATED_AT));
        verify(userMapper).selectAdministrationUsers(
                argThat(page -> page.getCurrent() == 3 && page.getSize() == 2),
                eq("alice"),
                eq(0),
                eq(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ALL))
        );
    }

    @Test
    void userPageMasksContactInformationWithoutChangingOtherFields() {
        SysUserEntity maskedUser = user(TARGET_USER_ID, "bob", "Bob", 1);
        maskedUser.setEmail("bob.long.name@example.com");
        maskedUser.setPhone("13812345678");
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        mapperPage.setRecords(List.of(maskedUser));
        when(userMapper.selectAdministrationUsers(any(), eq("bob"), eq(0), any())).thenReturn(mapperPage);

        PageResult<UserPageResponse> result = queryService.pageUsers(new UserPageRequest("bob", 0, 1L, 20L));

        assertThat(result.getRecords()).singleElement().isEqualTo(new UserPageResponse(
                "60", "bob", "Bob", "b***@example.com", "138****5678", "7", 1, CREATED_AT));
    }

    @Test
    void userPageMaskingHandlesShortLocalPartsShortPhonesAndNullContacts() {
        SysUserEntity shortEmailUser = user(61L, "a", "A", 1);
        shortEmailUser.setEmail("a@example.com");
        SysUserEntity nullContactUser = user(62L, "null-contact", "Null Contact", 1);
        nullContactUser.setEmail(null);
        nullContactUser.setPhone(null);
        SysUserEntity shortPhoneUser = user(63L, "short-phone", "Short Phone", 1);
        shortPhoneUser.setPhone("1234567");
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        mapperPage.setRecords(List.of(shortEmailUser, nullContactUser, shortPhoneUser));
        when(userMapper.selectAdministrationUsers(any(), eq("short"), eq(0), any())).thenReturn(mapperPage);

        PageResult<UserPageResponse> result = queryService.pageUsers(new UserPageRequest("short", 0, 1L, 20L));

        assertThat(result.getRecords()).extracting(UserPageResponse::email, UserPageResponse::phone)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("a***@example.com", "138****0000"),
                        org.assertj.core.groups.Tuple.tuple(null, null),
                        org.assertj.core.groups.Tuple.tuple("s***@example.com", "1******")
                );
    }

    @Test
    void userPagePassesResolvedAllScopeToMapper() {
        when(dataScopeResolver.resolve(anyLong())).thenAnswer(invocation ->
                new DataScopeContext(invocation.getArgument(0), 7L, "/root", DataScope.ALL));
        when(permissionService.loadPermissions(anyLong()))
                .thenReturn(Set.of("system:user:assign-role"));
        when(userRoleMapper.selectRoleIdsByUserId(anyLong())).thenReturn(List.of(2L));
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        when(userMapper.selectAdministrationUsers(any(), isNull(), isNull(), any())).thenReturn(mapperPage);

        queryService.pageUsers(new UserPageRequest(null, null, 1L, 20L));

        verify(userMapper).selectAdministrationUsers(
                any(),
                isNull(),
                isNull(),
                eq(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ALL))
        );
    }

    @Test
    void userPagePassesOrgAndChildrenScopeToMapper() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_AND_CHILDREN));
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        when(userMapper.selectAdministrationUsers(any(), isNull(), isNull(), any())).thenReturn(mapperPage);

        queryService.pageUsers(new UserPageRequest(null, null, 1L, 20L));

        verify(userMapper).selectAdministrationUsers(
                any(),
                isNull(),
                isNull(),
                eq(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_AND_CHILDREN))
        );
    }

    @Test
    void userPagePassesOrgOnlyScopeToMapper() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_ONLY));
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        when(userMapper.selectAdministrationUsers(any(), isNull(), isNull(), any())).thenReturn(mapperPage);

        queryService.pageUsers(new UserPageRequest(null, null, 1L, 20L));

        verify(userMapper).selectAdministrationUsers(
                any(),
                isNull(),
                isNull(),
                eq(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_ONLY))
        );
    }

    @Test
    void userPagePassesSelfScopeToMapper() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.SELF));
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        when(userMapper.selectAdministrationUsers(any(), isNull(), isNull(), any())).thenReturn(mapperPage);

        queryService.pageUsers(new UserPageRequest(null, null, 1L, 20L));

        verify(userMapper).selectAdministrationUsers(
                any(),
                isNull(),
                isNull(),
                eq(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.SELF))
        );
    }

    @Test
    void detailRejectsTargetUserOutsideDataScope() {
        arrangeCurrentUserOutsideTargetScope();

        assertThatThrownBy(() -> queryService.detail(TARGET_USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void updateRejectsTargetUserOutsideDataScope() {
        arrangeCurrentUserOutsideTargetScope();

        assertThatThrownBy(() -> commandService.update(TARGET_USER_ID, updateRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userMapper, never()).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(userRoleMapper, never()).deleteByUserId(anyLong());
    }

    @Test
    void deleteRejectsTargetUserOutsideDataScope() {
        arrangeCurrentUserOutsideTargetScope();

        assertThatThrownBy(() -> commandService.delete(TARGET_USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userMapper, never()).deleteById(anyLong());
    }

    @Test
    void statusChangeRejectsTargetUserOutsideDataScope() {
        arrangeCurrentUserOutsideTargetScope();

        assertThatThrownBy(() -> commandService.changeStatus(TARGET_USER_ID, new UserStatusRequest(0)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userMapper, never()).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void passwordResetRejectsTargetUserOutsideDataScope() {
        arrangeCurrentUserOutsideTargetScope();

        assertThatThrownBy(() -> commandService.resetPassword(
                TARGET_USER_ID,
                new UserResetPasswordRequest("replacement-strong-password")
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
            assertThat(exception.getStatus()).isEqualTo(404);
            assertThat(exception.getMessage()).isEqualTo("Data not found");
        });

        verify(userMapper, never()).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void roleAssignmentRejectsTargetUserOutsideDataScope() {
        arrangeCurrentUserOutsideTargetScope();

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void createRejectsTargetOrganizationOutsideDataScope() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_ONLY));
        when(orgMapper.selectById(8L)).thenReturn(activeOrg(8L, "Outside"));
        when(userMapper.countDuplicateUsername("alice", null)).thenReturn(0L);
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));

        UserCreateRequest request = new UserCreateRequest(
                "alice",
                "Alice",
                "different-strong-password",
                "alice@example.com",
                "13800000000",
                "8",
                Set.of("2"),
                1,
                "Created"
        );

        assertThatThrownBy(() -> commandService.create(request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userMapper, never()).insert(any(SysUserEntity.class));
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void createReturnsGenericNotFoundForDisabledOrganizationOutsideScope() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_ONLY));
        SysOrgEntity disabledOrg = activeOrg(8L, "Outside");
        disabledOrg.setStatus(0);
        when(orgMapper.selectById(8L)).thenReturn(disabledOrg);

        UserCreateRequest request = new UserCreateRequest(
                "alice",
                "Alice",
                "different-strong-password",
                "alice@example.com",
                "13800000000",
                "8",
                Set.of("2"),
                1,
                "Created"
        );

        assertThatThrownBy(() -> commandService.create(request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userMapper, never()).insert(any(SysUserEntity.class));
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void updateReturnsGenericNotFoundForDestinationOrganizationOutsideScope() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_ONLY));
        when(userMapper.selectAnyStatusById(TARGET_USER_ID))
                .thenReturn(user(TARGET_USER_ID, "alice", "Alice", 1));
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        SysOrgEntity disabledDestination = activeOrg(8L, "Outside");
        disabledDestination.setStatus(0);
        when(orgMapper.selectById(8L)).thenReturn(disabledDestination);

        assertThatThrownBy(() -> commandService.update(TARGET_USER_ID, new UserUpdateRequest(
                "Destination Updated",
                "destination@example.com",
                "13912345678",
                "8",
                Set.of("2"),
                "Must not be written"
        ))).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
            assertThat(exception.getStatus()).isEqualTo(404);
            assertThat(exception.getMessage()).isEqualTo("Data not found");
        });

        verify(userMapper, never()).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    private void arrangeCurrentUserOutsideTargetScope() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(CURRENT_USER_ID, 7L, "/root", DataScope.ORG_ONLY));
        SysUserEntity target = user(TARGET_USER_ID, "target", "Target", 1);
        target.setOrgId(8L);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(target);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(target);
        when(orgMapper.selectById(8L)).thenReturn(activeOrg(8L, "Outside"));
    }

    @Test
    void pageRequestNormalizesMissingAndInvalidPagination() {
        assertThat(new UserPageRequest(null, null, null, null).normalizedPage()).isEqualTo(1L);
        assertThat(new UserPageRequest(null, null, null, null).normalizedSize()).isEqualTo(20L);
        assertThat(new UserPageRequest("alice", 1, 0L, 0L).normalizedPage()).isEqualTo(1L);
        assertThat(new UserPageRequest("alice", 1, 0L, 0L).normalizedSize()).isEqualTo(20L);
        assertThat(new UserPageRequest("alice", 1, 999L, 999L).normalizedPage()).isEqualTo(999L);
        assertThat(new UserPageRequest("alice", 1, 999L, 999L).normalizedSize()).isEqualTo(200L);
    }

    @Test
    void getRolesReturnsStringRoleIdsForActiveUser() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(userRoleMapper.selectRoleIdsByUserId(TARGET_USER_ID)).thenReturn(List.of(2L, 3L));

        UserRolesResponse response = queryService.getUserRoles(TARGET_USER_ID);

        assertThat(response).isEqualTo(new UserRolesResponse("60", List.of("2", "3")));
    }

    @Test
    void getRolesRejectsTargetUserOutsideDataScopeWithoutReturningRoleIds() {
        arrangeCurrentUserOutsideTargetScope();
        when(userRoleMapper.selectRoleIdsByUserId(TARGET_USER_ID)).thenReturn(List.of(2L, 3L));

        assertThatThrownBy(() -> queryService.getUserRoles(TARGET_USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(userRoleMapper, never()).selectRoleIdsByUserId(TARGET_USER_ID);
    }

    @Test
    void assignmentRejectsMissingTargetUserWithoutReplacingLinks() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> assignmentService.assignUserRoles(404L, new UserRoleAssignRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                });

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsDeletedTargetUserWithoutReplacingLinks() {
        currentUser(CURRENT_USER_ID);
        SysUserEntity deleted = user(TARGET_USER_ID, "target", "Target", 1);
        deleted.setDeleted(1);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(deleted);

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND));

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsDisabledTargetUserWithoutReplacingLinks() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 0));

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND));

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsMissingDisabledAndDeletedRoles() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("999"))))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("999"));
        SysRoleEntity disabledRole = role(3L, "DISABLED");
        disabledRole.setStatus(0);
        assertUnavailableRoleIsRejected(disabledRole);
        SysRoleEntity deletedRole = role(4L, "DELETED");
        deletedRole.setDeleted(1);
        assertUnavailableRoleIsRejected(deletedRole);

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    private void assertUnavailableRoleIsRejected(SysRoleEntity rejectedRole) {
        when(roleMapper.selectActiveRolesByIds(Set.of(rejectedRole.getId())))
                .thenReturn(List.of(rejectedRole));
        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of(String.valueOf(rejectedRole.getId())))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).contains(String.valueOf(rejectedRole.getId()));
                });
    }

    @Test
    void onlyCurrentSuperAdminMayGrantSuperAdmin() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(roleMapper.selectActiveRolesByIds(Set.of(1L, 2L)))
                .thenReturn(List.of(role(1L, "SUPER_ADMIN"), role(2L, "USER")));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("1", "2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).contains("SUPER_ADMIN");
                });

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void nonSuperAssignerCannotDemoteAnotherSuperAdmin() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);
        when(permissionService.isSuperAdmin(TARGET_USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).contains("SUPER_ADMIN");
                });

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void currentSuperAdminMayGrantSuperAdminToAnotherUser() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(roleMapper.selectActiveRolesByIds(Set.of(1L, 2L)))
                .thenReturn(List.of(role(1L, "SUPER_ADMIN"), role(2L, "USER")));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);

        assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("1", "2")));

        verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(1L));
        verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(2L));
    }

    @Test
    void userCannotRemoveTheirOwnSuperAdminRole() {
        currentUser(TARGET_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));
        when(permissionService.isSuperAdmin(TARGET_USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).contains("own SUPER_ADMIN");
                });

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRunsInTransactionRollsBackAndNormalizesDuplicateRoleIds() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        RuntimeException insertFailure = new IllegalStateException("insert failed");
        doThrow(insertFailure).when(userRoleMapper)
                .insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(2L));

        UserAdminController controller = new UserAdminController(queryService, commandService, assignmentService);
        assertThatThrownBy(() -> controller.assignUserRoles(
                TARGET_USER_ID,
                new UserRoleAssignRequest(Set.of("2", "02"))
        )).isSameAs(insertFailure);

        InOrder ordered = inOrder(transactionManager, userRoleMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        ordered.verify(userRoleMapper, Mockito.times(1))
                .insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(2L));
        ordered.verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
    }

    @Test
    void successfulReplacementCommitsTransaction() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        assignmentService.assignUserRoles(TARGET_USER_ID, new UserRoleAssignRequest(Set.of("2")));

        InOrder ordered = inOrder(transactionManager, userRoleMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        ordered.verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(2L));
        ordered.verify(transactionManager).commit(transaction);
        verify(transactionManager, never()).rollback(transaction);
    }

    @Test
    void detailMapsMaskedContactsOrganizationRolesAndTimestamps() {
        SysUserEntity target = user(TARGET_USER_ID, "alice", "Alice", 0);
        target.setLastLoginAt(CREATED_AT.plusHours(2));
        target.setRemark("Operations lead");
        SysOrgEntity org = new SysOrgEntity();
        org.setId(7L);
        org.setName("Operations");
        org.setStatus(1);
        org.setDeleted(0);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(target);
        when(orgMapper.selectById(7L)).thenReturn(org);
        when(userRoleMapper.selectRoleIdsByUserId(TARGET_USER_ID)).thenReturn(List.of(2L, 3L));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L, 3L)))
                .thenReturn(List.of(role(2L, "USER"), role(3L, "AUDITOR")));

        UserDetailResponse response = queryService.detail(TARGET_USER_ID);

        assertThat(response).isEqualTo(new UserDetailResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                "Operations",
                0,
                List.of("2", "3"),
                List.of("USER", "AUDITOR"),
                CREATED_AT.plusHours(2),
                CREATED_AT,
                "Operations lead"
        ));
    }

    @Test
    void createRejectsDuplicateUsernameBeforeSavingAnything() {
        currentUser(CURRENT_USER_ID);
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(userMapper.countDuplicateUsername("alice", null)).thenReturn(1L);

        assertThatThrownBy(() -> commandService.create(createRequest("alice", Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).contains("Username").contains("alice");
                });

        verify(userMapper, never()).insert(any(SysUserEntity.class));
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void createValidatesActiveOrganizationAndRoles() {
        currentUser(CURRENT_USER_ID);
        SysOrgEntity disabledOrg = new SysOrgEntity();
        disabledOrg.setId(7L);
        disabledOrg.setStatus(0);
        disabledOrg.setDeleted(0);
        when(userMapper.countDuplicateUsername("alice", null)).thenReturn(0L);
        when(orgMapper.selectById(7L)).thenReturn(disabledOrg);
        when(roleMapper.selectActiveRolesByIds(Set.of(999L))).thenReturn(List.of());

        assertThatThrownBy(() -> commandService.create(createRequest("alice", Set.of("999"))))
                .isInstanceOf(BusinessException.class);

        verify(userMapper, never()).insert(any(SysUserEntity.class));
        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void createHashesPasswordWithBCryptAndSavesRolesTransactionally() {
        currentUser(CURRENT_USER_ID);
        SysOrgEntity org = activeOrg();
        when(userMapper.countDuplicateUsername("alice", null)).thenReturn(0L);
        when(orgMapper.selectById(7L)).thenReturn(org);
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "User")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        doAnswer(invocation -> {
            SysUserEntity saved = invocation.getArgument(0);
            saved.setId(99L);
            return 1;
        }).when(userMapper).insert(any(SysUserEntity.class));

        UserDetailResponse response = commandService.create(createRequest("alice", Set.of("2")));

        assertThat(response.id()).isEqualTo("99");
        assertThat(response.username()).isEqualTo("alice");
        assertThat(response.email()).isEqualTo("a***@example.com");
        ArgumentCaptor<SysUserEntity> userCaptor = ArgumentCaptor.forClass(SysUserEntity.class);
        verify(userMapper).insert(userCaptor.capture());
        assertThat(passwordEncoder.matches("different-strong-password", userCaptor.getValue().getPasswordHash()))
                .isTrue();
        verify(userRoleMapper).insertAssignedRole(anyLong(), eq(99L), eq(2L));
        verify(transactionManager).commit(transaction);
    }

    @Test
    void createRequiresRoleAssignmentPermissionBeforeSavingUserOrRoles() {
        currentUser(CURRENT_USER_ID);
        when(permissionService.loadPermissions(CURRENT_USER_ID)).thenReturn(Set.of("system:user:create"));
        when(userMapper.countDuplicateUsername("alice", null)).thenReturn(0L);
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "User")));

        assertThatThrownBy(() -> commandService.create(createRequest("alice", Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
                    assertThat(exception.getStatus()).isEqualTo(403);
                    assertThat(exception.getMessage()).isEqualTo("Permission denied");
                });

        verify(userMapper, never()).insert(any(SysUserEntity.class));
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void updateAllowsUnchangedRolesWithoutRoleAssignmentPermission() {
        currentUser(CURRENT_USER_ID);
        when(permissionService.loadPermissions(CURRENT_USER_ID)).thenReturn(Set.of("system:user:update"));
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Old", 1));
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(userRoleMapper.selectRoleIdsByUserId(TARGET_USER_ID)).thenReturn(List.of(2L));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "User")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);

        UserDetailResponse response = commandService.update(TARGET_USER_ID, updateRequest(Set.of("2")));

        assertThat(response.username()).isEqualTo("alice");
        verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(userRoleMapper, never()).deleteByUserId(TARGET_USER_ID);
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(2L));
        verify(transactionManager).commit(transaction);
    }

    @Test
    void updateRequiresRoleAssignmentPermissionWhenRolesChange() {
        currentUser(CURRENT_USER_ID);
        when(permissionService.loadPermissions(CURRENT_USER_ID)).thenReturn(Set.of("system:user:update"));
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Alice", 1));
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(userRoleMapper.selectRoleIdsByUserId(TARGET_USER_ID)).thenReturn(List.of(2L));
        when(roleMapper.selectActiveRolesByIds(Set.of(3L))).thenReturn(List.of(role(3L, "Manager")));

        assertThatThrownBy(() -> commandService.update(TARGET_USER_ID, updateRequest(Set.of("3"))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
                    assertThat(exception.getStatus()).isEqualTo(403);
                    assertThat(exception.getMessage()).isEqualTo("Permission denied");
                });

        verify(userMapper, never()).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(userRoleMapper, never()).deleteByUserId(TARGET_USER_ID);
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(3L));
    }

    @Test
    void updateChangesProfileOrganizationAndRolesButNotIdentityCredentials() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Old", 1));
        when(orgMapper.selectById(8L)).thenReturn(activeOrg(8L, "Engineering"));
        when(roleMapper.selectActiveRolesByIds(Set.of(3L))).thenReturn(List.of(role(3L, "Manager")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);

        UserDetailResponse response = commandService.update(TARGET_USER_ID, new UserUpdateRequest(
                "Alice Updated",
                "new@example.com",
                "13912345678",
                "8",
                Set.of("3"),
                "Updated"
        ));

        assertThat(response.username()).isEqualTo("alice");
        assertThat(response.email()).isEqualTo("n***@example.com");
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<SysUserEntity>> wrapperCaptor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(userMapper).update(isNull(), wrapperCaptor.capture());
        String sqlSet = ((com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserEntity>)
                wrapperCaptor.getValue()).getSqlSet();
        assertThat(sqlSet).contains("nickname=").contains("email=").contains("phone=").contains("org_id=");
        assertThat(sqlSet).doesNotContain("username=").doesNotContain("password_hash=");
        verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(3L));
        verify(transactionManager).commit(transaction);
    }

    @Test
    void updateRetainsRoleSetAndRollsBackWhenReplacementFails() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Alice", 1));
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(roleMapper.selectActiveRolesByIds(Set.of(3L))).thenReturn(List.of(role(3L, "Manager")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        RuntimeException insertFailure = new IllegalStateException("role insert failed");
        doThrow(insertFailure).when(userRoleMapper)
                .insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(3L));

        assertThatThrownBy(() -> commandService.update(TARGET_USER_ID, updateRequest(Set.of("3"))))
                .isSameAs(insertFailure);

        InOrder ordered = inOrder(transactionManager, userMapper, userRoleMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        ordered.verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        ordered.verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(3L));
        ordered.verify(transactionManager).rollback(transaction);
    }

    @Test
    void statusCannotDisableSelf() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(CURRENT_USER_ID)).thenReturn(user(CURRENT_USER_ID, "current", "Current", 1));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> commandService.changeStatus(CURRENT_USER_ID, new UserStatusRequest(0)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("own account"));

        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void statusProtectsBuiltInAdminAndSuperAdminFromOrdinaryActors() {
        currentUser(CURRENT_USER_ID);
        SysUserEntity builtInAdmin = user(TARGET_USER_ID, "admin", "Built-in Admin", 1);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(builtInAdmin);
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> commandService.changeStatus(TARGET_USER_ID, new UserStatusRequest(0)))
                .isInstanceOf(BusinessException.class);
        assertThat(builtInAdmin.getStatus()).isEqualTo(1);

        SysUserEntity superAdmin = user(61L, "super", "Super Admin", 1);
        when(userMapper.selectAnyStatusById(61L)).thenReturn(superAdmin);
        when(roleMapper.selectRoleCodesIgnoringUserStatus(61L)).thenReturn(List.of("SUPER_ADMIN"));
        assertThatThrownBy(() -> commandService.changeStatus(61L, new UserStatusRequest(0)))
                .isInstanceOf(BusinessException.class);
        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));

        SysUserEntity ordinaryDisabledUser = user(62L, "ordinary", "Ordinary", 0);
        when(userMapper.selectAnyStatusById(62L)).thenReturn(ordinaryDisabledUser);
        when(roleMapper.selectRoleCodesIgnoringUserStatus(62L)).thenReturn(List.of());

        currentUser(61L);
        when(permissionService.isSuperAdmin(61L)).thenReturn(true);
        commandService.changeStatus(62L, new UserStatusRequest(1));
        verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void statusProtectsConfiguredInitialAdminIdentity() {
        currentUser(CURRENT_USER_ID);
        SysUserEntity configuredAdmin = user(TARGET_USER_ID, "rbac-admin", "Configured Admin", 1);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(configuredAdmin);
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        UserAdminValidator configuredAdminValidator = new UserAdminValidator(
                userMapper,
                roleMapper,
                orgMapper,
                dataScopeResolver,
                new DataScopeGuard(),
                permissionService,
                "rbac-admin"
        );
        UserAdminCommandService configuredAdminService = new UserAdminCommandService(
                configuredAdminValidator,
                assembler,
                assignmentService,
                userMapper,
                userRoleMapper,
                permissionService,
                passwordEncoder,
                transactionTemplate,
                refreshTokenMapper
        );
        assertThatThrownBy(() -> configuredAdminService.changeStatus(TARGET_USER_ID, new UserStatusRequest(0)))
                .isInstanceOf(BusinessException.class);

        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void deleteCannotTargetSelfOrBuiltInAdmin() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(CURRENT_USER_ID)).thenReturn(user(CURRENT_USER_ID, "current", "Current", 1));
        assertThatThrownBy(() -> commandService.delete(CURRENT_USER_ID)).isInstanceOf(BusinessException.class);

        SysUserEntity builtInAdmin = user(TARGET_USER_ID, "admin", "Built-in Admin", 1);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(builtInAdmin);
        assertThatThrownBy(() -> commandService.delete(TARGET_USER_ID)).isInstanceOf(BusinessException.class);

        verify(userMapper, never()).deleteById(anyLong());
    }

    @Test
    void ordinaryAdminCannotDeleteSuperAdminTarget() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "super", "Super", 1));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);
        when(roleMapper.selectRoleCodesIgnoringUserStatus(TARGET_USER_ID)).thenReturn(List.of("SUPER_ADMIN"));

        assertThatThrownBy(() -> commandService.delete(TARGET_USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("SUPER_ADMIN"));

        verify(userMapper, never()).deleteById(anyLong());
    }

    @Test
    void resetPasswordValidatesStrengthAndStoresBCryptHash() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Alice", 1));
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);

        assertThatThrownBy(() -> commandService.resetPassword(TARGET_USER_ID, new UserResetPasswordRequest("short")))
                .isInstanceOf(BusinessException.class);

        commandService.resetPassword(TARGET_USER_ID, new UserResetPasswordRequest("replacement-strong-password"));
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<SysUserEntity>> wrapperCaptor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(userMapper).update(isNull(), wrapperCaptor.capture());
        String sqlSet = ((com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<SysUserEntity>)
                wrapperCaptor.getValue()).getSqlSet();
        assertThat(sqlSet).contains("password_hash=");
        assertThat(sqlSet).doesNotContain("username=");
    }

    @Test
    void resetPasswordRevokesRefreshTokensInThePasswordTransaction() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Alice", 1));
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        when(refreshTokenMapper.revokeAllByUserId(eq(TARGET_USER_ID), any(LocalDateTime.class))).thenReturn(1);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        commandService.resetPassword(TARGET_USER_ID, new UserResetPasswordRequest("replacement-strong-password"));

        InOrder ordered = inOrder(transactionManager, userMapper, refreshTokenMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        ordered.verify(refreshTokenMapper).revokeAllByUserId(eq(TARGET_USER_ID), any(LocalDateTime.class));
        ordered.verify(transactionManager).commit(transaction);
    }

    @Test
    void resetPasswordRollsBackWhenRefreshTokenRevocationFails() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "alice", "Alice", 1));
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        RuntimeException revokeFailure = new IllegalStateException("revoke failed");
        doThrow(revokeFailure).when(refreshTokenMapper)
                .revokeAllByUserId(eq(TARGET_USER_ID), any(LocalDateTime.class));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        assertThatThrownBy(() -> commandService.resetPassword(
                TARGET_USER_ID,
                new UserResetPasswordRequest("replacement-strong-password")
        )).isSameAs(revokeFailure);

        verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
    }

    @Test
    void resetPasswordRejectsBuiltInAdminTargetForOrdinaryActor() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "admin", "Built-in Admin", 1));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> commandService.resetPassword(TARGET_USER_ID, new UserResetPasswordRequest("replacement-strong-password")))
                .isInstanceOf(BusinessException.class);

        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void disabledSuperAdminCannotBeUpdatedByOrdinaryActorButCurrentSuperAdminMayRecover() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID))
                .thenReturn(user(TARGET_USER_ID, "super", "Super Admin", 0));
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));
        when(roleMapper.selectRoleCodesIgnoringUserStatus(TARGET_USER_ID)).thenReturn(List.of("SUPER_ADMIN"));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> commandService.update(TARGET_USER_ID, updateRequest(Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("SUPER_ADMIN"));
        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(userRoleMapper, never()).deleteByUserId(anyLong());

        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);

        UserDetailResponse response = commandService.update(TARGET_USER_ID, updateRequest(Set.of("2")));

        assertThat(response.id()).isEqualTo("60");
        verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), anyLong());
        verify(transactionManager).commit(transaction);
    }

    @Test
    void disabledSuperAdminCannotBeDeletedByOrdinaryActorButCurrentSuperAdminMayRecover() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID))
                .thenReturn(user(TARGET_USER_ID, "super", "Super Admin", 0));
        when(roleMapper.selectRoleCodesIgnoringUserStatus(TARGET_USER_ID)).thenReturn(List.of("SUPER_ADMIN"));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> commandService.delete(TARGET_USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("SUPER_ADMIN"));
        verify(userMapper, never()).deleteById(anyLong());

        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);
        commandService.delete(TARGET_USER_ID);
        verify(userMapper).deleteById(TARGET_USER_ID);
    }

    @Test
    void disabledSuperAdminCannotBeResetByOrdinaryActorButCurrentSuperAdminMayRecover() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID))
                .thenReturn(user(TARGET_USER_ID, "super", "Super Admin", 0));
        when(roleMapper.selectRoleCodesIgnoringUserStatus(TARGET_USER_ID)).thenReturn(List.of("SUPER_ADMIN"));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> commandService.resetPassword(
                TARGET_USER_ID, new UserResetPasswordRequest("replacement-strong-password")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("SUPER_ADMIN"));
        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));

        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);
        when(userMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        commandService.resetPassword(TARGET_USER_ID, new UserResetPasswordRequest("replacement-strong-password"));
        verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void disabledSuperAdminCannotBeEnabledByOrdinaryActorButCurrentSuperAdminMayEnable() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID))
                .thenReturn(user(TARGET_USER_ID, "super", "Super Admin", 0));
        when(roleMapper.selectRoleCodesIgnoringUserStatus(TARGET_USER_ID)).thenReturn(List.of("SUPER_ADMIN"));
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> commandService.changeStatus(TARGET_USER_ID, new UserStatusRequest(1)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("SUPER_ADMIN"));
        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));

        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);
        commandService.changeStatus(TARGET_USER_ID, new UserStatusRequest(1));
        verify(userMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void builtInAdminCannotBeDisabledByAnyActor() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectAnyStatusById(TARGET_USER_ID))
                .thenReturn(user(TARGET_USER_ID, BUILT_IN_ADMIN_USERNAME, "Built-in Admin", 1));
        when(roleMapper.selectRoleCodesIgnoringUserStatus(TARGET_USER_ID)).thenReturn(List.of());
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> commandService.changeStatus(TARGET_USER_ID, new UserStatusRequest(0)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("Built-in admin"));
        verify(userMapper, never()).update(any(SysUserEntity.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void createRejectsHistoricalSoftDeletedUsername() {
        currentUser(CURRENT_USER_ID);
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(userMapper.countDuplicateUsername("archived", null)).thenReturn(1L);

        assertThatThrownBy(() -> commandService.create(createRequest("archived", Set.of("2"))))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).contains("archived"));

        verify(userMapper, never()).insert(any(SysUserEntity.class));
    }

    @Test
    void createSetsCreatedAtBeforePersistence() {
        currentUser(CURRENT_USER_ID);
        java.util.concurrent.atomic.AtomicReference<java.time.LocalDateTime> persistedCreatedAt =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(userMapper.countDuplicateUsername("alice", null)).thenReturn(0L);
        when(orgMapper.selectById(7L)).thenReturn(activeOrg());
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role(2L, "USER")));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        doAnswer(invocation -> {
            SysUserEntity saved = invocation.getArgument(0);
            saved.setId(99L);
            persistedCreatedAt.set(saved.getCreatedAt());
            return 1;
        }).when(userMapper).insert(any(SysUserEntity.class));

        UserDetailResponse response = commandService.create(createRequest("alice", Set.of("2")));

        assertThat(persistedCreatedAt.get()).isNotNull();
        assertThat(response.createdAt()).isEqualTo(persistedCreatedAt.get());
    }

    @Test
    void controllerContractsUseStringApiIdsAndExactSeededPermissions() throws Exception {
        UserAdminController controller = new UserAdminController(queryService, commandService, assignmentService);

        assertThat(controller.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value()).containsExactly("/api/system");

        Method pageMethod = UserAdminController.class.getMethod("pageUsers", UserPageRequest.class);
        GetMapping getMapping = pageMethod.getAnnotation(GetMapping.class);
        assertThat(getMapping).isNotNull();
        assertThat(getMapping.value()).containsExactly("/users");
        assertThat(pageMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:list')");
        assertThat(pageMethod.getReturnType()).isEqualTo(Result.class);
        assertThat(pageMethod.getGenericReturnType()).isInstanceOf(ParameterizedType.class);
        assertThat(((ParameterizedType) pageMethod.getGenericReturnType()).getRawType()).isEqualTo(Result.class);
        Type nestedPageType = ((ParameterizedType) pageMethod.getGenericReturnType()).getActualTypeArguments()[0];
        assertThat(((ParameterizedType) nestedPageType).getRawType()).isEqualTo(PageResult.class);
        assertThat(((ParameterizedType) nestedPageType).getActualTypeArguments())
                .containsExactly(UserPageResponse.class);

        Method getMethod = UserAdminController.class.getMethod("getUserRoles", Long.class);
        GetMapping rolesMapping = getMethod.getAnnotation(GetMapping.class);
        assertThat(rolesMapping).isNotNull();
        assertThat(rolesMapping.value()).containsExactly("/users/{userId}/roles");
        assertThat(getMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:assign-role')");
        assertThat(getMethod.getGenericReturnType()).isInstanceOf(ParameterizedType.class);
        assertActualType(getMethod.getGenericReturnType(), Result.class, UserRolesResponse.class);
        assertThat(getMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();

        Method assignMethod = UserAdminController.class.getMethod(
                "assignUserRoles", Long.class, UserRoleAssignRequest.class);
        PutMapping putMapping = assignMethod.getAnnotation(PutMapping.class);
        assertThat(putMapping).isNotNull();
        assertThat(putMapping.value()).containsExactly("/users/{userId}/roles");
        assertThat(assignMethod.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:user:assign-role')");
        assertThat(assignMethod.getReturnType()).isEqualTo(Result.class);
        assertThat(assignMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();
        assertThat(assignMethod.getParameters()[1].getAnnotation(RequestBody.class)).isNotNull();

        Method detailMethod = UserAdminController.class.getMethod("detail", Long.class);
        GetMapping detailMapping = detailMethod.getAnnotation(GetMapping.class);
        assertThat(detailMapping.value()).containsExactly("/users/{id}");
        assertThat(detailMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:list')");
        assertActualType(detailMethod.getGenericReturnType(), Result.class, UserDetailResponse.class);
        assertThat(detailMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();

        Method createMethod = UserAdminController.class.getMethod("create", UserCreateRequest.class);
        PostMapping createMapping = createMethod.getAnnotation(PostMapping.class);
        assertThat(createMapping.value()).containsExactly("/users");
        assertThat(createMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:create')");
        assertActualType(createMethod.getGenericReturnType(), Result.class, UserDetailResponse.class);
        assertThat(createMethod.getParameters()[0].getAnnotation(Valid.class)).isNotNull();
        assertThat(createMethod.getParameters()[0].getAnnotation(RequestBody.class)).isNotNull();

        Method updateMethod = UserAdminController.class.getMethod("update", Long.class, UserUpdateRequest.class);
        PutMapping updateMapping = updateMethod.getAnnotation(PutMapping.class);
        assertThat(updateMapping.value()).containsExactly("/users/{id}");
        assertThat(updateMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:update')");
        assertActualType(updateMethod.getGenericReturnType(), Result.class, UserDetailResponse.class);

        Method deleteMethod = UserAdminController.class.getMethod("delete", Long.class);
        DeleteMapping deleteMapping = deleteMethod.getAnnotation(DeleteMapping.class);
        assertThat(deleteMapping.value()).containsExactly("/users/{id}");
        assertThat(deleteMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:delete')");
        assertActualType(deleteMethod.getGenericReturnType(), Result.class, Void.class);

        Method statusMethod = UserAdminController.class.getMethod("changeStatus", Long.class, UserStatusRequest.class);
        PatchMapping statusMapping = statusMethod.getAnnotation(PatchMapping.class);
        assertThat(statusMapping.value()).containsExactly("/users/{id}/status");
        assertThat(statusMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:update')");
        assertActualType(statusMethod.getGenericReturnType(), Result.class, Void.class);

        Method resetMethod = UserAdminController.class.getMethod("resetPassword", Long.class, UserResetPasswordRequest.class);
        PatchMapping resetMapping = resetMethod.getAnnotation(PatchMapping.class);
        assertThat(resetMapping.value()).containsExactly("/users/{id}/password");
        assertThat(resetMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:user:reset-password')");
        assertActualType(resetMethod.getGenericReturnType(), Result.class, Void.class);

        Type roleIdsType = UserRoleAssignRequest.class.getRecordComponents()[0].getGenericType();
        assertThat(roleIdsType).isInstanceOf(ParameterizedType.class);
        ParameterizedType parameterizedRoleIds = (ParameterizedType) roleIdsType;
        assertThat(parameterizedRoleIds.getRawType()).isEqualTo(Set.class);
        assertThat(parameterizedRoleIds.getActualTypeArguments()).containsExactly(String.class);
    }

    private UserCreateRequest createRequest(String username, Set<String> roleIds) {
        return new UserCreateRequest(
                username,
                "Alice",
                "different-strong-password",
                "alice@example.com",
                "13800000000",
                "7",
                roleIds,
                1,
                "Created"
        );
    }

    private UserUpdateRequest updateRequest(Set<String> roleIds) {
        return new UserUpdateRequest("Alice", "alice@example.com", "13800000000", "7", roleIds, "Updated");
    }

    private SysOrgEntity activeOrg() {
        return activeOrg(7L, "Operations");
    }

    private SysOrgEntity activeOrg(Long id, String name) {
        SysOrgEntity org = new SysOrgEntity();
        org.setId(id);
        org.setName(name);
        org.setStatus(1);
        org.setDeleted(0);
        return org;
    }

    private void assertActualType(Type type, Class<?> rawType, Class<?> argumentType) {
        ParameterizedType parameterizedType = (ParameterizedType) type;
        assertThat(parameterizedType.getRawType()).isEqualTo(rawType);
        assertThat(parameterizedType.getActualTypeArguments()).containsExactly(argumentType);
    }

    private void currentUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, "current"), List.of()));
    }

    private SysUserEntity user(Long id, String username, String nickname, Integer status) {
        SysUserEntity user = new SysUserEntity();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash("password-hash");
        user.setNickname(nickname);
        user.setEmail(username + "@example.com");
        user.setPhone("13800000000");
        user.setOrgId(7L);
        user.setCreatedAt(CREATED_AT);
        user.setStatus(status);
        user.setDeleted(0);
        return user;
    }

    private SysRoleEntity role(Long id, String code) {
        SysRoleEntity role = new SysRoleEntity();
        role.setId(id);
        role.setName(code);
        role.setCode(code);
        role.setStatus(1);
        role.setDeleted(0);
        return role;
    }
}
