package com.meridian.modules.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.dto.UserPageRequest;
import com.meridian.modules.system.dto.UserPageResponse;
import com.meridian.modules.system.dto.UserRoleAssignRequest;
import com.meridian.modules.system.dto.UserRolesResponse;
import com.meridian.modules.system.entity.SysRoleEntity;
import com.meridian.modules.system.entity.SysUserEntity;
import com.meridian.modules.system.mapper.SysRoleMapper;
import com.meridian.modules.system.mapper.SysUserMapper;
import com.meridian.modules.system.mapper.SysUserRoleMapper;
import com.meridian.modules.system.web.UserAdminController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.RequirePermission;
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
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemUserAdminServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long TARGET_USER_ID = 60L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 23, 9, 30);

    private SysUserMapper userMapper;
    private SysRoleMapper roleMapper;
    private SysUserRoleMapper userRoleMapper;
    private SystemPermissionService permissionService;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemUserAdminService service;

    @BeforeEach
    void setUp() {
        userMapper = Mockito.mock(SysUserMapper.class);
        roleMapper = Mockito.mock(SysRoleMapper.class);
        userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
        permissionService = Mockito.mock(SystemPermissionService.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemUserAdminService(
                userMapper,
                roleMapper,
                userRoleMapper,
                permissionService,
                transactionTemplate
        );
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
        when(userMapper.selectAdministrationUsers(any(), eq("alice"), eq(0))).thenReturn(mapperPage);

        PageResult<UserPageResponse> result = service.pageUsers(
                new UserPageRequest("  alice  ", 0, 3L, 2L));

        assertThat(result.getPage()).isEqualTo(3);
        assertThat(result.getSize()).isEqualTo(2);
        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getRecords()).singleElement().isEqualTo(new UserPageResponse(
                "60", "alice", "Alice", "a***@example.com", "138****0000", "7", 1, CREATED_AT));
        verify(userMapper).selectAdministrationUsers(
                argThat(page -> page.getCurrent() == 3 && page.getSize() == 2),
                eq("alice"),
                eq(0)
        );
    }

    @Test
    void userPageMasksContactInformationWithoutChangingOtherFields() {
        SysUserEntity maskedUser = user(TARGET_USER_ID, "bob", "Bob", 1);
        maskedUser.setEmail("bob.long.name@example.com");
        maskedUser.setPhone("13812345678");
        Page<SysUserEntity> mapperPage = new Page<>(1L, 20L);
        mapperPage.setRecords(List.of(maskedUser));
        when(userMapper.selectAdministrationUsers(any(), eq("bob"), eq(0))).thenReturn(mapperPage);

        PageResult<UserPageResponse> result = service.pageUsers(new UserPageRequest("bob", 0, 1L, 20L));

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
        when(userMapper.selectAdministrationUsers(any(), eq("short"), eq(0))).thenReturn(mapperPage);

        PageResult<UserPageResponse> result = service.pageUsers(new UserPageRequest("short", 0, 1L, 20L));

        assertThat(result.getRecords()).extracting(UserPageResponse::email, UserPageResponse::phone)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("a***@example.com", "138****0000"),
                        org.assertj.core.groups.Tuple.tuple(null, null),
                        org.assertj.core.groups.Tuple.tuple("s***@example.com", "1******")
                );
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

        UserRolesResponse response = service.getUserRoles(TARGET_USER_ID);

        assertThat(response).isEqualTo(new UserRolesResponse("60", List.of("2", "3")));
    }

    @Test
    void assignmentRejectsMissingTargetUserWithoutReplacingLinks() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.assignUserRoles(404L, Set.of(2L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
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

        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(2L)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND));

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsDisabledTargetUserWithoutReplacingLinks() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 0));

        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(2L)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND));

        verify(userRoleMapper, never()).deleteByUserId(anyLong());
        verify(userRoleMapper, never()).insertAssignedRole(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsMissingDisabledAndDeletedRoles() {
        currentUser(CURRENT_USER_ID);
        when(userMapper.selectById(TARGET_USER_ID)).thenReturn(user(TARGET_USER_ID, "target", "Target", 1));

        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(999L)))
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
        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(rejectedRole.getId())))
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

        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(1L, 2L)))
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

        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(2L)))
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

        service.assignUserRoles(TARGET_USER_ID, Set.of(1L, 2L));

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

        assertThatThrownBy(() -> service.assignUserRoles(TARGET_USER_ID, Set.of(2L)))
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

        UserAdminController controller = new UserAdminController(service);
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

        service.assignUserRoles(TARGET_USER_ID, Set.of(2L));

        InOrder ordered = inOrder(transactionManager, userRoleMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        ordered.verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), eq(2L));
        ordered.verify(transactionManager).commit(transaction);
        verify(transactionManager, never()).rollback(transaction);
    }

    @Test
    void controllerContractsUseStringApiIdsAndExactSeededPermissions() throws Exception {
        UserAdminController controller = new UserAdminController(service);

        assertThat(controller.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value()).containsExactly("/api/system");

        Method pageMethod = UserAdminController.class.getMethod("pageUsers", UserPageRequest.class);
        GetMapping getMapping = pageMethod.getAnnotation(GetMapping.class);
        assertThat(getMapping).isNotNull();
        assertThat(getMapping.value()).containsExactly("/users");
        assertThat(pageMethod.getAnnotation(RequirePermission.class).value()).isEqualTo("system:user:list");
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
        assertThat(getMethod.getAnnotation(RequirePermission.class).value()).isEqualTo("system:user:assign-role");
        assertThat(getMethod.getGenericReturnType()).isInstanceOf(ParameterizedType.class);
        assertActualType(getMethod.getGenericReturnType(), Result.class, UserRolesResponse.class);
        assertThat(getMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();

        Method assignMethod = UserAdminController.class.getMethod(
                "assignUserRoles", Long.class, UserRoleAssignRequest.class);
        PutMapping putMapping = assignMethod.getAnnotation(PutMapping.class);
        assertThat(putMapping).isNotNull();
        assertThat(putMapping.value()).containsExactly("/users/{userId}/roles");
        assertThat(assignMethod.getAnnotation(RequirePermission.class).value())
                .isEqualTo("system:user:assign-role");
        assertThat(assignMethod.getReturnType()).isEqualTo(Result.class);
        assertThat(assignMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();
        assertThat(assignMethod.getParameters()[1].getAnnotation(RequestBody.class)).isNotNull();

        Type roleIdsType = UserRoleAssignRequest.class.getRecordComponents()[0].getGenericType();
        assertThat(roleIdsType).isInstanceOf(ParameterizedType.class);
        ParameterizedType parameterizedRoleIds = (ParameterizedType) roleIdsType;
        assertThat(parameterizedRoleIds.getRawType()).isEqualTo(Set.class);
        assertThat(parameterizedRoleIds.getActualTypeArguments()).containsExactly(String.class);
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
        role.setCode(code);
        role.setStatus(1);
        role.setDeleted(0);
        return role;
    }
}
