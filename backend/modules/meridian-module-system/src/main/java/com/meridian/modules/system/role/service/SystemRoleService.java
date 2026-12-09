package com.meridian.modules.system.role.service;
import com.meridian.modules.system.menu.service.SystemMenuService;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.meridian.modules.system.role.dto.RoleMenuResponse;
import com.meridian.modules.system.role.dto.RoleSummaryResponse;
import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.role.mapper.SysRoleMenuMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.menu.model.MenuNode;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemRoleService {
    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";

    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SystemMenuService menuService;
    private final TransactionTemplate transactionTemplate;

    public SystemRoleService(
            SysRoleMapper roleMapper,
            SysMenuMapper menuMapper,
            SysRoleMenuMapper roleMenuMapper,
            SystemMenuService menuService,
            TransactionTemplate transactionTemplate
    ) {
        this.roleMapper = roleMapper;
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.menuService = menuService;
        this.transactionTemplate = transactionTemplate;
    }

    public List<RoleSummaryResponse> listRoles() {
        return roleMapper.selectAdministrationRoles().stream()
                .filter(this::isSelectableRole)
                .map(this::toRoleSummary)
                .toList();
    }

    public List<MenuNode> listAdministrationMenus() {
        return menuService.loadAdministrationTree();
    }

    public RoleMenuResponse getRoleMenus(Long roleId) {
        requireActiveRole(roleId);
        List<String> menuIds = roleMenuMapper.selectMenuIdsByRoleId(roleId).stream()
                .map(String::valueOf)
                .toList();
        return new RoleMenuResponse(String.valueOf(roleId), menuIds);
    }

    public void assignRoleMenus(Long roleId, Set<Long> menuIds) {
        requireSelectableMenuIds(menuIds);
        SysRoleEntity role = requireActiveRole(roleId);
        if (SUPER_ADMIN_ROLE_CODE.equals(role.getCode())) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Built-in SUPER_ADMIN role menus cannot be modified"
            );
        }

        Set<Long> requestedMenuIds = normalizeMenuIds(menuIds);
        Set<Long> selectableMenuIds = Set.copyOf(menuMapper.selectNavigationMenuIds());
        for (Long menuId : requestedMenuIds) {
            if (!selectableMenuIds.contains(menuId)) {
                throw invalidMenu(menuId);
            }
        }

        Map<Long, SysMenuEntity> menusById = menuMapper.selectAdministrationMenus().stream()
                .filter(menu -> isSelectableMenu(menu))
                .collect(Collectors.toMap(
                        SysMenuEntity::getId,
                        Function.identity(),
                        (left, right) -> left,
                        LinkedHashMap::new
                ));
        LinkedHashSet<Long> closedMenuIds = closeAncestors(requestedMenuIds, menusById);

        transactionTemplate.executeWithoutResult(status -> replaceRoleMenus(roleId, closedMenuIds));
    }

    private void replaceRoleMenus(Long roleId, Set<Long> menuIds) {
        roleMenuMapper.deleteByRoleId(roleId);
        for (Long menuId : menuIds) {
            roleMenuMapper.insertAssignedMenu(IdWorker.getId(), roleId, menuId);
        }
    }

    private SysRoleEntity requireActiveRole(Long roleId) {
        SysRoleEntity role = roleMapper.selectById(roleId);
        if (role == null || !isSelectableRole(role)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_NOT_FOUND,
                    "Role does not exist or is unavailable: " + roleId,
                    404
            );
        }
        return role;
    }

    private boolean isSelectableRole(SysRoleEntity role) {
        return role != null
                && Objects.equals(role.getDeleted(), 0)
                && Objects.equals(role.getStatus(), 1);
    }

    private RoleSummaryResponse toRoleSummary(SysRoleEntity role) {
        return new RoleSummaryResponse(
                String.valueOf(role.getId()),
                role.getName(),
                role.getCode(),
                role.getStatus(),
                DataScope.fromCode(role.getDataScope())
        );
    }

    private void requireSelectableMenuIds(Set<Long> menuIds) {
        if (menuIds == null || menuIds.isEmpty()) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "At least one menu ID is required"
            );
        }
    }

    private Set<Long> normalizeMenuIds(Set<Long> menuIds) {
        if (menuIds.stream().anyMatch(Objects::isNull)) {
            throw invalidMenu(null);
        }
        return menuIds.stream()
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private LinkedHashSet<Long> closeAncestors(
            Set<Long> requestedMenuIds,
            Map<Long, SysMenuEntity> menusById
    ) {
        LinkedHashSet<Long> closedMenuIds = new LinkedHashSet<>();
        for (Long requestedMenuId : requestedMenuIds) {
            Set<Long> traversalPath = new LinkedHashSet<>();
            Long currentMenuId = requestedMenuId;
            while (currentMenuId != null) {
                if (!traversalPath.add(currentMenuId)) {
                    throw new BusinessException(
                            StandardErrorCode.COMMON_SYSTEM_ERROR,
                            "Menu ancestry contains a cycle at menu " + currentMenuId
                    );
                }
                SysMenuEntity menu = menusById.get(currentMenuId);
                if (menu == null) {
                    throw invalidMenu(currentMenuId);
                }
                closedMenuIds.add(currentMenuId);
                currentMenuId = menu.getParentId();
            }
        }
        return closedMenuIds;
    }

    private boolean isSelectableMenu(SysMenuEntity menu) {
        return menu != null
                && menu.getId() != null
                && Objects.equals(menu.getDeleted(), 0)
                && Objects.equals(menu.getStatus(), 1);
    }

    private BusinessException invalidMenu(Long menuId) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Menu does not exist, is disabled, or is deleted: " + menuId
        );
    }
}
