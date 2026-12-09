package com.meridian.modules.system.menu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.meridian.modules.system.menu.dto.MenuCreateRequest;
import com.meridian.modules.system.menu.dto.MenuDetailResponse;
import com.meridian.modules.system.menu.dto.MenuUpdateRequest;
import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.modules.system.menu.web.MenuAdminController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class SystemMenuAdminServiceTest {

    private SysMenuMapper menuMapper;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemMenuAdminService service;

    @BeforeEach
    void setUp() {
        menuMapper = Mockito.mock(SysMenuMapper.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemMenuAdminService(menuMapper, transactionTemplate);
    }

    @Test
    void managementTreeIncludesDirectoriesMenusButtonsAndInvisibleRecords() {
        SysMenuEntity directory = menu(100L, null, "系统管理", 1, "/system", null, null, 100);
        SysMenuEntity page = menu(101L, 100L, "用户管理", 2, "/system/users", "system/users/index",
                "system:user:list", 101);
        SysMenuEntity invisiblePage = menu(104L, 100L, "组织管理", 2, "/system/orgs", "system/orgs/index",
                null, 104);
        invisiblePage.setVisible(0);
        SysMenuEntity button = menu(140L, 104L, "创建组织", 3, null, null, "system:org:create", 140);
        when(menuMapper.selectAdministrationMenus()).thenReturn(List.of(directory, page, invisiblePage, button));

        List<MenuDetailResponse> tree = service.listManagementTree();

        assertThat(tree).singleElement().satisfies(root -> {
            assertThat(root.id()).isEqualTo("100");
            assertThat(root.parentId()).isNull();
            assertThat(root.children()).extracting(MenuDetailResponse::id).containsExactly("101", "104");
            assertThat(root.children().get(1).visible()).isFalse();
            assertThat(root.children().get(1).children())
                    .extracting(MenuDetailResponse::id)
                    .containsExactly("140");
            assertThat(root.children().get(1).children().get(0).permission())
                    .isEqualTo("system:org:create");
        });
    }

    @Test
    void createValidatesParentExistsAndIsActive() {
        when(menuMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> service.create(create(1, "1")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                    assertThat(exception.getStatus()).isEqualTo(404);
                })
                .hasMessageContaining("Parent menu does not exist or is unavailable");

        SysMenuEntity disabledParent = menu(2L, null, "Disabled", null, null, null, null, 1);
        disabledParent.setStatus(0);
        when(menuMapper.selectById(2L)).thenReturn(disabledParent);
        assertThatThrownBy(() -> service.create(create(2, "2")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Parent menu does not exist or is unavailable");

        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
    }

    @Test
    void createRejectsDuplicateRoutePathWhenNonNull() {
        when(menuMapper.selectById(1L)).thenReturn(activeMenu(1L));
        when(menuMapper.countDuplicateRoutePath("/system/created", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.create(create(2, "1")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                .hasMessageContaining("Route path already exists");

        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
    }

    @Test
    void createRejectsDuplicatePermissionWhenNonNull() {
        when(menuMapper.selectById(1L)).thenReturn(activeMenu(1L));
        when(menuMapper.countDuplicateRoutePath("/system/new", null)).thenReturn(0L);
        when(menuMapper.countDuplicatePermission("system:new:create", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.create(action(3, "1")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR))
                .hasMessageContaining("Permission already exists");

        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
    }

    @Test
    void createRejectsRoutePathOnDirectoryAndActionTypes() {
        when(menuMapper.selectById(1L)).thenReturn(activeMenu(1L));

        assertThatThrownBy(() -> service.create(create(1, "1")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Type 1 directory cannot have a route path");

        MenuCreateRequest routeAction = new MenuCreateRequest(
                "Route action", 3, "1", "/system/action", null,
                "system:action:create", null, 10, true, 1, null);
        assertThatThrownBy(() -> service.create(routeAction))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Type 3 action cannot have a route path");

        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
    }

    @Test
    void createRejectsPermissionOnDirectoryType() {
        when(menuMapper.selectById(1L)).thenReturn(activeMenu(1L));
        MenuCreateRequest request = new MenuCreateRequest(
                "Directory", 1, "1", null, null, "system:directory:list", null, 1, true, 1, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Type 1 directory cannot have a permission");

        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
    }

    @Test
    void createRequiresComponentKeyForPageType() {
        when(menuMapper.selectById(1L)).thenReturn(activeMenu(1L));
        MenuCreateRequest request = new MenuCreateRequest(
                "Page", 2, "1", "/system/pages", null, null, null, 1, true, 1, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Type 2 page requires a component key");

        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
    }

    @Test
    void permissionUsesThreeSegmentValidator() {
        when(menuMapper.selectById(1L)).thenReturn(activeMenu(1L));
        MenuCreateRequest invalid = new MenuCreateRequest(
                "Action", 3, "1", null, null, "system.action", null, 1, true, 1, null);
        assertThatThrownBy(() -> service.create(invalid))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Permission must use three lowercase segments");

        MenuCreateRequest valid = new MenuCreateRequest(
                "Action", 3, "1", null, null, "system:user2:create", null, 1, true, 1, null);
        when(menuMapper.countDuplicatePermission("system:user2:create", null)).thenReturn(0L);

        service.create(valid);

        ArgumentCaptor<SysMenuEntity> inserted = ArgumentCaptor.forClass(SysMenuEntity.class);
        verify(menuMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getPermission()).isEqualTo("system:user2:create");
    }

    @Test
    void updateRejectsCycleThroughDisabledIntermediate() {
        SysMenuEntity target = activeMenu(10L);
        SysMenuEntity disabledChild = activeMenu(11L);
        disabledChild.setParentId(10L);
        disabledChild.setStatus(0);
        SysMenuEntity activeGrandchild = activeMenu(12L);
        activeGrandchild.setParentId(11L);
        when(menuMapper.selectById(10L)).thenReturn(target);
        when(menuMapper.selectById(12L)).thenReturn(activeGrandchild);
        when(menuMapper.selectExistingMenus())
                .thenReturn(List.of(target, disabledChild, activeGrandchild));

        assertThatThrownBy(() -> service.update(10L, update("12", "/system/updated")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cannot be moved under itself or a descendant");

        verify(menuMapper, never()).updateById(any(SysMenuEntity.class));
    }

    @Test
    void updateRejectsMovingMenuUnderItselfOrDescendant() {
        SysMenuEntity target = activeMenu(10L);
        SysMenuEntity descendant = activeMenu(11L);
        descendant.setParentId(10L);
        when(menuMapper.selectById(10L)).thenReturn(target);
        when(menuMapper.selectById(11L)).thenReturn(descendant);
        when(menuMapper.selectExistingMenus()).thenReturn(List.of(target, descendant));

        assertThatThrownBy(() -> service.update(10L, update("10", "10")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cannot be moved under itself or a descendant");

        assertThatThrownBy(() -> service.update(10L, update("11", "10")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cannot be moved under itself or a descendant");

        verify(menuMapper, never()).updateById(any(SysMenuEntity.class));
    }

    @Test
    void updateKeepsPathsUnchangedWhileValidatingUniqueRouteAndPermission() {
        SysMenuEntity target = activeMenu(10L);
        target.setParentId(1L);
        SysMenuEntity parent = activeMenu(1L);
        when(menuMapper.selectById(10L)).thenReturn(target);
        when(menuMapper.selectById(1L)).thenReturn(parent);
        when(menuMapper.selectAdministrationMenus()).thenReturn(List.of(parent, target));
        when(menuMapper.countDuplicateRoutePath("/system/updated", 10L)).thenReturn(0L);
        when(menuMapper.countDuplicatePermission("system:menu:update2", 10L)).thenReturn(1L, 0L);

        assertThatThrownBy(() -> service.update(10L, update("1", "/system/updated")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Permission already exists");

        MenuUpdateRequest request = update("1", "/system/updated");
        service.update(10L, request);

        ArgumentCaptor<SysMenuEntity> updated = ArgumentCaptor.forClass(SysMenuEntity.class);
        verify(menuMapper).updateById(updated.capture());
        assertThat(updated.getValue().getId()).isEqualTo(10L);
        assertThat(updated.getValue().getRoutePath()).isEqualTo("/system/updated");
        assertThat(updated.getValue().getPermission()).isEqualTo("system:menu:update2");
        verify(menuMapper, never()).insert(any(SysMenuEntity.class));
        verify(menuMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteRejectsMenusWithChildren() {
        when(menuMapper.selectById(10L)).thenReturn(activeMenu(10L));
        when(menuMapper.countChildren(10L)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(10L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Menu has child menus");

        verify(menuMapper, never()).countRoleAssignments(10L);
        verify(menuMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteRejectsMenusAssignedToRoles() {
        when(menuMapper.selectById(10L)).thenReturn(activeMenu(10L));
        when(menuMapper.countChildren(10L)).thenReturn(0L);
        when(menuMapper.countRoleAssignments(10L)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(10L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Menu is assigned to roles");

        verify(menuMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteClearsUniqueColumnsBeforeLogicalDelete() {
        when(menuMapper.selectById(10L)).thenReturn(activeMenu(10L));
        when(menuMapper.countChildren(10L)).thenReturn(0L);
        when(menuMapper.countRoleAssignments(10L)).thenReturn(0L);

        service.delete(10L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysMenuEntity>> wrapperCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        InOrder ordered = inOrder(menuMapper);
        ordered.verify(menuMapper).update(isNull(), wrapperCaptor.capture());
        ordered.verify(menuMapper).deleteById(10L);
        UpdateWrapper<SysMenuEntity> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSet()).contains("route_path=#{ew.paramNameValuePairs.");
        assertThat(wrapper.getSqlSet()).contains("permission=#{ew.paramNameValuePairs.");
        assertThat(wrapper.getParamNameValuePairs()).allSatisfy((key, value) -> assertThat(value).isNull());
    }

    @Test
    void deleteRollsBackClearingWhenLogicalDeleteFails() {
        when(menuMapper.selectById(10L)).thenReturn(activeMenu(10L));
        when(menuMapper.countChildren(10L)).thenReturn(0L);
        when(menuMapper.countRoleAssignments(10L)).thenReturn(0L);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        doThrow(new IllegalStateException("logical delete failed")).when(menuMapper).deleteById(10L);

        assertThatThrownBy(() -> service.delete(10L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("logical delete failed");

        verify(menuMapper).update(isNull(), any(UpdateWrapper.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void deleteLogicallyDeletesUnusedMenu() {
        when(menuMapper.selectById(10L)).thenReturn(activeMenu(10L));
        when(menuMapper.countChildren(10L)).thenReturn(0L);
        when(menuMapper.countRoleAssignments(10L)).thenReturn(0L);

        service.delete(10L);

        verify(menuMapper).deleteById(10L);
        verify(menuMapper, never()).updateById(any(SysMenuEntity.class));
    }

    @Test
    void controllerExposesMenuCrudRoutesAndPermissionsWithStringIds() throws Exception {
        assertThat(MenuAdminController.class.isAnnotationPresent(RestController.class)).isTrue();
        RequestMapping mapping = MenuAdminController.class.getAnnotation(RequestMapping.class);
        assertThat(mapping.value()).containsExactly("/api/system");
        Method create = MenuAdminController.class.getMethod("create", MenuCreateRequest.class);
        Method update = MenuAdminController.class.getMethod("update", Long.class, MenuUpdateRequest.class);
        Method delete = MenuAdminController.class.getMethod("delete", Long.class);

        assertThat(create.getAnnotation(PostMapping.class).value()).containsExactly("/menus");
        assertThat(create.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:menu:create')");
        assertThat(update.getAnnotation(PutMapping.class).value()).containsExactly("/menus/{id}");
        assertThat(update.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:menu:update')");
        assertThat(delete.getAnnotation(DeleteMapping.class).value()).containsExactly("/menus/{id}");
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:menu:delete')");

        ParameterizedType createResult = (ParameterizedType) create.getGenericReturnType();
        assertThat(createResult.getActualTypeArguments()).containsExactly(MenuDetailResponse.class);
        assertThat(MenuDetailResponse.class.getDeclaredField("id").getType()).isEqualTo(String.class);
        assertThat(MenuDetailResponse.class.getDeclaredField("parentId").getType()).isEqualTo(String.class);
        assertThat(create.getParameterTypes()[0].getDeclaredField("parentId").getType()).isEqualTo(String.class);
        assertThat(update.getParameterTypes()[1].getDeclaredField("parentId").getType()).isEqualTo(String.class);
    }

    private MenuCreateRequest create(Integer type, String parentId) {
        return new MenuCreateRequest(
                "Created", type, parentId, "/system/created", "system/created/index",
                "system:created:list", null, 10, true, 1, null);
    }

    private MenuCreateRequest action(Integer type, String parentId) {
        return new MenuCreateRequest(
                "Created action", type, parentId, null, null,
                "system:new:create", null, 10, true, 1, null);
    }

    private MenuUpdateRequest update(String parentId, String routePath) {
        return new MenuUpdateRequest(
                "Updated", 2, parentId, routePath, "system/updated/index",
                "system:menu:update2", "icon", 20, false, 0, "updated");
    }

    private SysMenuEntity activeMenu(Long id) {
        return menu(id, null, "Existing", 2, "/system/existing", "system/existing/index",
                "system:existing:list", 1);
    }

    private SysMenuEntity menu(
            Long id,
            Long parentId,
            String name,
            Integer type,
            String routePath,
            String componentKey,
            String permission,
            Integer sort
    ) {
        SysMenuEntity entity = new SysMenuEntity();
        entity.setId(id);
        entity.setParentId(parentId);
        entity.setName(name);
        entity.setType(type);
        entity.setRoutePath(routePath);
        entity.setComponentKey(componentKey);
        entity.setPermission(permission);
        entity.setIcon("icon");
        entity.setSort(sort);
        entity.setVisible(1);
        entity.setStatus(1);
        entity.setDeleted(0);
        return entity;
    }
}
