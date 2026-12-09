package com.meridian.modules.system.role.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.meridian.modules.system.role.dto.RoleCreateRequest;
import com.meridian.modules.system.role.dto.RoleDetailResponse;
import com.meridian.modules.system.role.dto.RoleUpdateRequest;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.role.web.RoleController;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

class SystemRoleAdminServiceTest {

    private static final Long ROLE_ID = 30L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 23, 9, 30);

    private SysRoleMapper roleMapper;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemRoleAdminService service;

    @BeforeEach
    void setUp() {
        roleMapper = Mockito.mock(SysRoleMapper.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemRoleAdminService(roleMapper, transactionTemplate);
    }

    @Test
    void listRolesMapsIdsToStringsAndIncludesDisabledRoles() {
        when(roleMapper.selectList(any())).thenReturn(List.of(
                role(ROLE_ID, "Administrator", "SUPER_ADMIN", 1),
                role(31L, "Disabled Role", "DISABLED_ROLE", 0)
        ));

        List<RoleDetailResponse> roles = service.listRoles();

        assertThat(roles).containsExactly(
                new RoleDetailResponse("30", "Administrator", "SUPER_ADMIN", null, 1, DataScope.SELF, CREATED_AT),
                new RoleDetailResponse("31", "Disabled Role", "DISABLED_ROLE", null, 0, DataScope.SELF, CREATED_AT)
        );
    }

    @Test
    void createInsertsRoleWithGeneratedIdAndStringResponseIds() {
        when(roleMapper.countDuplicateCode("OPERATOR", null)).thenReturn(0L);

        RoleDetailResponse response = service.create(new RoleCreateRequest(
                "Operator", "OPERATOR", "Runs operations", 1, null));

        ArgumentCaptor<SysRoleEntity> captor = ArgumentCaptor.forClass(SysRoleEntity.class);
        verify(roleMapper).insert(captor.capture());
        SysRoleEntity inserted = captor.getValue();
        assertThat(inserted.getId()).isNotNull();
        assertThat(inserted.getName()).isEqualTo("Operator");
        assertThat(inserted.getCode()).isEqualTo("OPERATOR");
        assertThat(inserted.getDescription()).isEqualTo("Runs operations");
        assertThat(inserted.getStatus()).isEqualTo(1);
        assertThat(inserted.getDeleted()).isEqualTo(0);
        assertThat(response.id()).isEqualTo(String.valueOf(inserted.getId()));
        assertThat(response.name()).isEqualTo("Operator");
        assertThat(response.code()).isEqualTo("OPERATOR");
        assertThat(response.description()).isEqualTo("Runs operations");
        assertThat(response.status()).isEqualTo(1);
        assertThat(response.createdAt()).isEqualTo(inserted.getCreatedAt());
    }

    @Test
    void listRolesIncludesDataScope() {
        when(roleMapper.selectList(any())).thenReturn(List.of(
                role(ROLE_ID, "Administrator", "SUPER_ADMIN", 1, DataScope.ALL)
        ));

        List<RoleDetailResponse> roles = service.listRoles();

        assertThat(roles).hasSize(1);
        assertThat(roles.get(0).dataScope()).isEqualTo(DataScope.ALL);
    }

    @Test
    void createStoresSelectedDataScope() {
        when(roleMapper.countDuplicateCode("OPERATOR", null)).thenReturn(0L);

        RoleDetailResponse response = service.create(new RoleCreateRequest(
                "Operator", "OPERATOR", "Runs operations", 1, DataScope.ORG_AND_CHILDREN));

        ArgumentCaptor<SysRoleEntity> captor = ArgumentCaptor.forClass(SysRoleEntity.class);
        verify(roleMapper).insert(captor.capture());
        assertThat(captor.getValue().getDataScope()).isEqualTo(2);
        assertThat(response.dataScope()).isEqualTo(DataScope.ORG_AND_CHILDREN);
    }

    @Test
    void createDefaultsOmittedDataScopeToSelf() {
        when(roleMapper.countDuplicateCode("OPERATOR", null)).thenReturn(0L);

        RoleDetailResponse response = service.create(new RoleCreateRequest(
                "Operator", "OPERATOR", "Runs operations", 1, null));

        ArgumentCaptor<SysRoleEntity> captor = ArgumentCaptor.forClass(SysRoleEntity.class);
        verify(roleMapper).insert(captor.capture());
        assertThat(captor.getValue().getDataScope()).isEqualTo(4);
        assertThat(response.dataScope()).isEqualTo(DataScope.SELF);
    }

    @Test
    void updateChangesSelectedDataScope() {
        SysRoleEntity existing = role(ROLE_ID, "Manager", "MANAGER", 1);
        existing.setDataScope(3);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(existing);
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        RoleDetailResponse response = service.update(ROLE_ID, new RoleUpdateRequest(
                "Manager", "Operations", 1, DataScope.ORG_AND_CHILDREN));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysRoleEntity>> wrapperCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(roleMapper).update(isNull(), wrapperCaptor.capture());
        UpdateWrapper<SysRoleEntity> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSet()).contains("data_scope=#{ew.paramNameValuePairs.");
        assertThat(wrapper.getParamNameValuePairs()).containsValue(2);
        assertThat(existing.getDataScope()).isEqualTo(2);
        assertThat(response.dataScope()).isEqualTo(DataScope.ORG_AND_CHILDREN);
    }

    @Test
    void updatePreservesOmittedDataScope() {
        SysRoleEntity existing = role(ROLE_ID, "Manager", "MANAGER", 1);
        existing.setDataScope(3);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(existing);
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        RoleDetailResponse response = service.update(
                ROLE_ID,
                new RoleUpdateRequest("Manager", "Operations", 1, null)
        );

        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysRoleEntity>> wrapperCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(roleMapper).update(isNull(), wrapperCaptor.capture());
        UpdateWrapper<SysRoleEntity> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSet()).contains("data_scope=#{ew.paramNameValuePairs.");
        assertThat(wrapper.getParamNameValuePairs()).containsValue(3);
        assertThat(existing.getDataScope()).isEqualTo(3);
        assertThat(response.dataScope()).isEqualTo(DataScope.ORG_ONLY);
    }

    @Test
    void updateWithOmittedDataScopeRejectsInvalidStoredDataScopeWithoutUpdating() {
        SysRoleEntity existing = role(ROLE_ID, "Manager", "MANAGER", 1);
        existing.setDataScope(99);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(existing);

        assertThatThrownBy(() -> service.update(
                ROLE_ID,
                new RoleUpdateRequest("Manager", "Operations", 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getMessage()).isEqualTo("Unknown data scope code: 99");
        });

        assertThat(existing.getDataScope()).isEqualTo(99);
        verify(roleMapper, never()).update(any(), any());
    }

    @Test
    void invalidStoredDataScopeIsRejectedWithCommonValidationError() {
        SysRoleEntity invalid = role(ROLE_ID, "Manager", "MANAGER", 1);
        invalid.setDataScope(99);
        when(roleMapper.selectList(any())).thenReturn(List.of(invalid));

        assertThatThrownBy(service::listRoles)
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).contains("Unknown data scope code: 99");
                });
    }

    @Test
    void invalidDataScopeTextCannotDeserializeIntoRoleRequests() {
        ObjectMapper objectMapper = new ObjectMapper();

        assertThatThrownBy(() -> objectMapper.readValue(
                """
                {"name":"Operator","code":"OPERATOR","status":1,"dataScope":"INVALID"}
                """,
                RoleCreateRequest.class))
                .isInstanceOf(MismatchedInputException.class)
                .hasMessageContaining("INVALID");

        assertThatThrownBy(() -> objectMapper.readValue(
                """
                {"name":"Operator","status":1,"dataScope":"INVALID"}
                """,
                RoleUpdateRequest.class))
                .isInstanceOf(MismatchedInputException.class)
                .hasMessageContaining("INVALID");
    }

    @Test
    void createValidatesUniqueRoleCode() {
        when(roleMapper.countDuplicateCode("OPERATOR", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.create(new RoleCreateRequest("Operator", "OPERATOR", null, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getStatus()).isEqualTo(400);
                })
                .hasMessageContaining("Role code already exists");

        verify(roleMapper, never()).insert(any(SysRoleEntity.class));
    }

    @Test
    void createRejectsMalformedRoleCode() {
        try (ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();
            assertThat(validator.validate(validCreateRequest())).isEmpty();

            List<String> invalidCodes = Arrays.asList(
                    null,
                    "",
                    "   ",
                    "operator",
                    "1OPERATOR",
                    "A",
                    "OP-ERATOR",
                    "OPERATOR!",
                    "O".repeat(65)
            );
            for (String code : invalidCodes) {
                RoleCreateRequest request = new RoleCreateRequest("Operator", code, null, 1, null);
                assertThat(validator.validate(request))
                        .as("code %s must be rejected", code)
                        .anySatisfy(violation -> {
                            assertThat(violation.getPropertyPath().toString()).isEqualTo("code");
                            assertThat(violation.getMessage()).isNotBlank();
                        });
            }

            assertThat(validator.validate(new RoleCreateRequest("Operator", "O".repeat(64), null, 1, null)))
                    .isEmpty();
            assertThat(validator.validate(new RoleCreateRequest("Operator", "A_1", null, 1, null)))
                    .isEmpty();
        }
    }

    @Test
    void updateChangesNameDescriptionStatusButNotCode() {
        SysRoleEntity existing = role(ROLE_ID, "Old Name", "MANAGER", 1);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(existing);
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        RoleDetailResponse response = service.update(ROLE_ID,
                new RoleUpdateRequest("New Name", "Updated description", 0, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysRoleEntity>> wrapperCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(roleMapper).update(isNull(), wrapperCaptor.capture());
        UpdateWrapper<SysRoleEntity> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSet())
                .contains("name=#{ew.paramNameValuePairs.")
                .contains("description=#{ew.paramNameValuePairs.")
                .contains("status=#{ew.paramNameValuePairs.")
                .doesNotContain("code=");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue("New Name")
                .containsValue("Updated description")
                .containsValue(0);

        assertThat(existing.getCode()).isEqualTo("MANAGER");
        assertThat(existing.getName()).isEqualTo("New Name");
        assertThat(existing.getDescription()).isEqualTo("Updated description");
        assertThat(existing.getStatus()).isEqualTo(0);
        assertThat(response.id()).isEqualTo("30");
        assertThat(response.name()).isEqualTo("New Name");
        assertThat(response.code()).isEqualTo("MANAGER");
        assertThat(response.description()).isEqualTo("Updated description");
        assertThat(response.status()).isEqualTo(0);
    }

    @Test
    void updatePersistsNullDescriptionInsteadOfOmittingTheColumn() {
        SysRoleEntity existing = role(ROLE_ID, "Old Name", "MANAGER", 1);
        existing.setDescription("Old description");
        when(roleMapper.selectById(ROLE_ID)).thenReturn(existing);
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        service.update(ROLE_ID, new RoleUpdateRequest("Cleared name", null, 1, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysRoleEntity>> wrapperCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(roleMapper).update(isNull(), wrapperCaptor.capture());
        UpdateWrapper<SysRoleEntity> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSet()).contains("description=#{ew.paramNameValuePairs.");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(null)
                .containsValue("Cleared name");
    }

    @Test
    void updateRejectsDisablingRoleAssignedToActiveUsers() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID, "Manager", "MANAGER", 1));
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(2L);

        assertThatThrownBy(() -> service.update(ROLE_ID,
                new RoleUpdateRequest("Manager", null, 0, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                .hasMessageContaining("assigned to active users");

        verify(roleMapper, never()).update(any(), any());
    }

    @Test
    void superAdminUpdateAndDeleteAreRejected() {
        SysRoleEntity superAdmin = role(ROLE_ID, "Super Admin", "SUPER_ADMIN", 1);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(superAdmin);
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        assertThatThrownBy(() -> service.update(ROLE_ID, new RoleUpdateRequest("Renamed", null, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                .hasMessageContaining("SUPER_ADMIN");
        verify(roleMapper, never()).update(any(), any());

        assertThatThrownBy(() -> service.delete(ROLE_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                .hasMessageContaining("SUPER_ADMIN");
        verify(roleMapper, never()).deleteMenuLinks(any());
        verify(roleMapper, never()).deleteRoleWithTombstonedCode(any(), any(), any());
    }

    @Test
    void builtInRolesCannotBeDeleted() {
        for (String code : Set.of("SUPER_ADMIN", "SYSTEM_ADMIN", "USER")) {
            SysRoleEntity builtIn = role(ROLE_ID, code, code, 1);
            when(roleMapper.selectById(ROLE_ID)).thenReturn(builtIn);

            assertThatThrownBy(() -> service.delete(ROLE_ID))
                    .as("built-in role %s must not be deletable", code)
                    .isInstanceOfSatisfying(BusinessException.class, exception ->
                            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                    .hasMessageContaining("built-in");
        }

        verify(roleMapper, never()).deleteMenuLinks(any());
        verify(roleMapper, never()).deleteRoleWithTombstonedCode(any(), any(), any());
    }

    @Test
    void deleteRejectsRoleAssignedToActiveUsers() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID, "Manager", "MANAGER", 1));
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(ROLE_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                .hasMessageContaining("assigned to active users");

        verify(roleMapper, never()).deleteMenuLinks(any());
        verify(roleMapper, never()).deleteRoleWithTombstonedCode(any(), any(), any());
    }

    @Test
    void deleteCleansRoleMenuLinksAndTombstonesCodeTransactionally() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID, "Manager", "MANAGER", 1));
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        service.delete(ROLE_ID);

        InOrder ordered = inOrder(roleMapper);
        ordered.verify(roleMapper).deleteMenuLinks(ROLE_ID);
        ordered.verify(roleMapper).deleteRoleWithTombstonedCode(ROLE_ID, "DEL_30_MANAGER", "MANAGER");
    }

    @Test
    void deleteTombstoneCodeIsTruncatedToRoleCodeColumnLength() {
        String maxCode = "O".repeat(64);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID, "Manager", maxCode, 1));
        when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

        service.delete(ROLE_ID);

        String expectedTombstone = ("DEL_" + ROLE_ID + "_" + maxCode).substring(0, 64);
        assertThat(expectedTombstone).hasSize(64);
        verify(roleMapper).deleteRoleWithTombstonedCode(ROLE_ID, expectedTombstone, maxCode);
        assertThat(SystemRoleAdminService.tombstoneCode(ROLE_ID, maxCode)).hasSize(64);
        assertThat(SystemRoleAdminService.tombstoneCode(ROLE_ID, "AB")).isEqualTo("DEL_30_AB");
    }

    @Test
    void roleCrudEndpointsExposeStringIdsAndPermissions() throws Exception {
        Method create = RoleController.class.getMethod("create", RoleCreateRequest.class);
        Method update = RoleController.class.getMethod("update", Long.class, RoleUpdateRequest.class);
        Method delete = RoleController.class.getMethod("delete", Long.class);

        assertThat(create.getAnnotation(PostMapping.class).value()).containsExactly("/roles");
        assertThat(create.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:role:create')");
        assertThat(update.getAnnotation(PutMapping.class).value()).containsExactly("/roles/{id}");
        assertThat(update.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:role:update')");
        assertThat(delete.getAnnotation(DeleteMapping.class).value()).containsExactly("/roles/{id}");
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:role:delete')");

        ParameterizedType createResult = (ParameterizedType) create.getGenericReturnType();
        assertThat(createResult.getActualTypeArguments()).containsExactly(RoleDetailResponse.class);
        assertThat(RoleDetailResponse.class.getDeclaredField("id").getType()).isEqualTo(String.class);
        assertThat(RoleCreateRequest.class.getDeclaredField("code").getAnnotation(jakarta.validation.constraints.Pattern.class))
                .isNotNull();
    }

    private RoleCreateRequest validCreateRequest() {
        return new RoleCreateRequest("Operator", "OPERATOR", "Runs operations", 1, null);
    }

    private SysRoleEntity role(Long id, String name, String code, Integer status) {
        return role(id, name, code, status, DataScope.SELF);
    }

    private SysRoleEntity role(
            Long id, String name, String code, Integer status, DataScope dataScope) {
        SysRoleEntity entity = new SysRoleEntity();
        entity.setId(id);
        entity.setName(name);
        entity.setCode(code);
        entity.setStatus(status);
        entity.setDataScope(dataScope.getCode());
        entity.setDeleted(0);
        entity.setCreatedAt(CREATED_AT);
        return entity;
    }
}
