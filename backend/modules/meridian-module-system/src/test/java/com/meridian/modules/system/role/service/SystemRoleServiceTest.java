package com.meridian.modules.system.role.service;
import com.meridian.modules.system.menu.service.SystemMenuAdminService;
import com.meridian.modules.system.menu.service.SystemMenuService;

import com.meridian.modules.system.role.dto.RoleMenuAssignRequest;
import com.meridian.modules.system.role.dto.RoleMenuResponse;
import com.meridian.modules.system.role.dto.RoleSummaryResponse;
import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.role.mapper.SysRoleMenuMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.menu.model.MenuNode;
import com.meridian.modules.system.menu.web.MenuAdminController;
import com.meridian.modules.system.role.web.RoleController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import com.meridian.platform.core.error.StandardErrorCode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemRoleServiceTest {

    private SysRoleMapper roleMapper;
    private SysMenuMapper menuMapper;
    private SysRoleMenuMapper roleMenuMapper;
    private SystemMenuService menuService;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemRoleService service;

    @BeforeEach
    void setUp() {
        roleMapper = Mockito.mock(SysRoleMapper.class);
        menuMapper = Mockito.mock(SysMenuMapper.class);
        roleMenuMapper = Mockito.mock(SysRoleMenuMapper.class);
        menuService = Mockito.mock(SystemMenuService.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemRoleService(
                roleMapper,
                menuMapper,
                roleMenuMapper,
                menuService,
                transactionTemplate
        );
    }

    @Test
    void roleSelectorExcludesDeletedAndDisabledRolesAndMapsDataScope() {
        SysRoleEntity active = role(9L, "Operator", "OPERATOR", 1, 0);
        active.setDataScope(DataScope.ORG_AND_CHILDREN.getCode());
        SysRoleEntity disabled = role(10L, "Disabled", "DISABLED", 0, 0);
        SysRoleEntity deleted = role(11L, "Deleted", "DELETED", 1, 1);
        when(roleMapper.selectAdministrationRoles()).thenReturn(List.of(active, disabled, deleted));

        List<RoleSummaryResponse> roles = service.listRoles();

        assertThat(roles)
                .singleElement()
                .isEqualTo(new RoleSummaryResponse(
                        "9",
                        "Operator",
                        "OPERATOR",
                        1,
                        DataScope.ORG_AND_CHILDREN
                ));
    }

    @Test
    void getRoleMenusReturnsStringMenuIds() {
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Operator", "OPERATOR", 1, 0));
        when(roleMenuMapper.selectMenuIdsByRoleId(9L)).thenReturn(List.of(10L, 11L));

        RoleMenuResponse response = service.getRoleMenus(9L);

        assertThat(response.roleId()).isEqualTo("9");
        assertThat(response.menuIds()).containsExactly("10", "11");
    }

    @Test
    void assignmentRejectsMissingRoleWithoutReplacingLinks() {
        when(roleMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.assignRoleMenus(404L, Set.of(10L)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> {
                            assertThat(exception.getErrorCode())
                                    .isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                            assertThat(exception.getStatus()).isEqualTo(404);
                        });

        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
        verify(roleMenuMapper, never()).insertAssignedMenu(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsDeletedRoleWithoutReplacingLinks() {
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Deleted", "OPERATOR", 1, 1));

        assertThatThrownBy(() -> service.assignRoleMenus(9L, Set.of(10L)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(StandardErrorCode.COMMON_NOT_FOUND));

        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
        verify(roleMenuMapper, never()).insertAssignedMenu(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsSuperAdminModification() {
        when(roleMapper.selectById(1L)).thenReturn(role(1L, "Super Admin", "SUPER_ADMIN", 1, 0));

        assertThatThrownBy(() -> service.assignRoleMenus(1L, Set.of(10L)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> {
                            assertThat(exception.getErrorCode())
                                    .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                            assertThat(exception.getStatus()).isEqualTo(400);
                        });

        verify(menuMapper, never()).selectNavigationMenuIds();
        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
        verify(roleMenuMapper, never()).insertAssignedMenu(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsMissingMenu() {
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Operator", "OPERATOR", 1, 0));
        when(menuMapper.selectNavigationMenuIds()).thenReturn(List.of(10L, 11L));

        assertThatThrownBy(() -> service.assignRoleMenus(9L, Set.of(999L)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR));

        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
        verify(roleMenuMapper, never()).insertAssignedMenu(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsDisabledAndDeletedMenus() {
        SysMenuEntity disabledMenu = menu(10L, null);
        disabledMenu.setStatus(0);
        SysMenuEntity deletedMenu = menu(11L, null);
        deletedMenu.setDeleted(1);
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Operator", "OPERATOR", 1, 0));
        when(menuMapper.selectNavigationMenuIds()).thenReturn(List.of(10L, 11L));
        when(menuMapper.selectAdministrationMenus()).thenReturn(List.of(disabledMenu, deletedMenu));

        assertThatThrownBy(() -> service.assignRoleMenus(9L, Set.of(10L)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getMessage()).contains("10"));
        assertThatThrownBy(() -> service.assignRoleMenus(9L, Set.of(11L)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getMessage()).contains("11"));

        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
        verify(roleMenuMapper, never()).insertAssignedMenu(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentRejectsNullMenuIdWithoutReplacingLinks() {
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Operator", "OPERATOR", 1, 0));
        LinkedHashSet<Long> menuIds = new LinkedHashSet<>();
        menuIds.add(null);

        assertThatThrownBy(() -> service.assignRoleMenus(9L, menuIds))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR));

        verify(roleMenuMapper, never()).deleteByRoleId(anyLong());
        verify(roleMenuMapper, never()).insertAssignedMenu(anyLong(), anyLong(), anyLong());
    }

    @Test
    void assignmentAddsMissingAncestorsAndNormalizesDuplicateMenuIds() {
        SysMenuEntity root = menu(10L, null);
        SysMenuEntity directory = menu(11L, 10L);
        SysMenuEntity action = menu(110L, 11L);
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Operator", "OPERATOR", 1, 0));
        when(menuMapper.selectNavigationMenuIds()).thenReturn(List.of(10L, 11L, 110L));
        when(menuMapper.selectAdministrationMenus()).thenReturn(List.of(root, directory, action));
        LinkedHashSet<Long> duplicateInput = new LinkedHashSet<>(List.of(110L, 110L));

        service.assignRoleMenus(9L, duplicateInput);

        ArgumentCaptor<Long> generatedIds = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Long> assignedMenuIds = ArgumentCaptor.forClass(Long.class);
        verify(roleMenuMapper, Mockito.times(3))
                .insertAssignedMenu(generatedIds.capture(), eq(9L), assignedMenuIds.capture());
        assertThat(assignedMenuIds.getAllValues())
                .containsExactlyInAnyOrder(10L, 11L, 110L);
        assertThat(generatedIds.getAllValues()).allSatisfy(id -> {
            assertThat(id).isNotNull();
            assertThat(id).isPositive();
        });
        InOrder ordered = inOrder(roleMenuMapper);
        ordered.verify(roleMenuMapper).deleteByRoleId(9L);
        ordered.verify(roleMenuMapper, Mockito.times(3))
                .insertAssignedMenu(anyLong(), eq(9L), anyLong());
    }

    @Test
    void assignmentRunsInTransactionAndRollsBackWhenReplacementFails() {
        when(roleMapper.selectById(9L)).thenReturn(role(9L, "Operator", "OPERATOR", 1, 0));
        when(menuMapper.selectNavigationMenuIds()).thenReturn(List.of(10L));
        when(menuMapper.selectAdministrationMenus()).thenReturn(List.of(menu(10L, null)));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        RuntimeException insertFailure = new IllegalStateException("insert failed");
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        doThrow(insertFailure).when(roleMenuMapper)
                .insertAssignedMenu(anyLong(), eq(9L), eq(10L));

        assertThatThrownBy(() -> service.assignRoleMenus(9L, Set.of(10L)))
                .isSameAs(insertFailure);

        InOrder ordered = inOrder(transactionManager, roleMenuMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(roleMenuMapper).deleteByRoleId(9L);
        ordered.verify(roleMenuMapper).insertAssignedMenu(anyLong(), eq(9L), eq(10L));
        ordered.verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
    }

    @Test
    void administrationMenusDelegateToMenuService() {
        List<MenuNode> expected = List.of(new MenuNode(
                "10", null, "System", 1, "/system", null, null, null, 10, true, List.of()));
        when(menuService.loadAdministrationTree()).thenReturn(expected);

        List<MenuNode> menus = service.listAdministrationMenus();

        assertThat(menus).isSameAs(expected);
    }

    @Test
    void controllerContractsUseStringApiIdsAndSeededThreeSegmentPermissions() throws Exception {
        RoleController roleController = new RoleController(
                service, Mockito.mock(SystemRoleAdminService.class));
        MenuAdminController menuAdminController = new MenuAdminController(Mockito.mock(SystemMenuAdminService.class));

        assertThat(roleController.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(roleController.getClass().getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");
        assertGetMapping(roleController, "listRoles", "system:role:list",
                com.meridian.platform.core.result.Result.class, null);
        assertGetMapping(roleController, "getRoleMenus", "system:role:assign-menu",
                com.meridian.platform.core.result.Result.class, Long.class);
        assertPutAssignment(roleController);
        assertGetMapping(menuAdminController, "listAdministrationMenus", "system:menu:list",
                com.meridian.platform.core.result.Result.class, null);
        assertRequestMenuIdsAreStrings();
    }

    private void assertGetMapping(
            Object controller,
            String methodName,
            String permission,
            Class<?> returnType,
            Class<?> firstParameterType
    ) throws Exception {
        Class<?>[] parameterTypes = firstParameterType == null
                ? new Class<?>[0]
                : new Class<?>[]{firstParameterType};
        Method method = controller.getClass().getMethod(methodName, parameterTypes);
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        assertThat(mapping).isNotNull();
        assertThat(method.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_" + permission + "')");
        assertThat(method.getReturnType()).isEqualTo(returnType);
        assertThat(mapping.value()).isNotEmpty();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");
    }

    private void assertPutAssignment(Object controller) throws Exception {
        Method method = controller.getClass().getMethod(
                "assignRoleMenus", Long.class, RoleMenuAssignRequest.class);
        PutMapping mapping = method.getAnnotation(PutMapping.class);
        assertThat(mapping).isNotNull();
        assertThat(method.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:role:assign-menu')");
        assertThat(method.getReturnType())
                .isEqualTo(com.meridian.platform.core.result.Result.class);
        assertThat(mapping.value()).isNotEmpty();
    }

    private void assertRequestMenuIdsAreStrings() throws Exception {
        Type componentType = RoleMenuAssignRequest.class.getRecordComponents()[0].getGenericType();
        assertThat(componentType).isInstanceOf(ParameterizedType.class);
        ParameterizedType parameterizedType = (ParameterizedType) componentType;
        assertThat(parameterizedType.getRawType()).isEqualTo(Set.class);
        assertThat(parameterizedType.getActualTypeArguments()).containsExactly(String.class);
    }

    private SysRoleEntity role(
            Long id,
            String name,
            String code,
            Integer status,
            Integer deleted
    ) {
        SysRoleEntity entity = new SysRoleEntity();
        entity.setId(id);
        entity.setName(name);
        entity.setCode(code);
        entity.setStatus(status);
        entity.setDeleted(deleted);
        return entity;
    }

    private SysMenuEntity menu(Long id, Long parentId) {
        SysMenuEntity entity = new SysMenuEntity();
        entity.setId(id);
        entity.setParentId(parentId);
        entity.setStatus(1);
        entity.setDeleted(0);
        return entity;
    }
}
