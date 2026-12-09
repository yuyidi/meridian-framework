package com.meridian.modules.system.menu.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.meridian.modules.system.menu.dto.MenuCreateRequest;
import com.meridian.modules.system.menu.dto.MenuDetailResponse;
import com.meridian.modules.system.menu.dto.MenuUpdateRequest;
import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.permission.PermissionCodeValidator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class SystemMenuAdminService {

    private final SysMenuMapper menuMapper;
    private final TransactionTemplate transactionTemplate;

    public SystemMenuAdminService(SysMenuMapper menuMapper, TransactionTemplate transactionTemplate) {
        this.menuMapper = menuMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public List<MenuDetailResponse> listManagementTree() {
        List<SysMenuEntity> menus = menuMapper.selectAdministrationMenus().stream()
                .sorted(Comparator.comparing(SysMenuEntity::getSort,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysMenuEntity::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        return buildDetailTree(menus);
    }

    public MenuDetailResponse create(MenuCreateRequest request) {
        Long parentId = parseId(request.parentId());
        SysMenuEntity parent = requireParent(parentId);
        requireValidMenuShape(request.type(), request.routePath(), request.componentKey(),
                request.permission(), null);

        SysMenuEntity menu = new SysMenuEntity();
        menu.setId(IdWorker.getId());
        menu.setParentId(parentId);
        menu.setName(request.name());
        menu.setType(request.type());
        menu.setRoutePath(request.routePath());
        menu.setComponentKey(request.componentKey());
        menu.setPermission(request.permission());
        menu.setIcon(request.icon());
        menu.setSort(request.sort());
        menu.setVisible(toVisible(request.visible()));
        menu.setStatus(request.status());
        menu.setRemark(request.remark());
        menu.setDeleted(0);
        menuMapper.insert(menu);
        return toDetailResponse(menu);
    }

    public MenuDetailResponse update(Long id, MenuUpdateRequest request) {
        SysMenuEntity target = requireMenu(id);
        Long parentId = parseId(request.parentId());
        SysMenuEntity parent = requireParent(parentId);
        requireAvailableParent(target, parent);
        requireValidMenuShape(request.type(), request.routePath(), request.componentKey(),
                request.permission(), id);

        target.setParentId(parentId);
        target.setName(request.name());
        target.setType(request.type());
        target.setRoutePath(request.routePath());
        target.setComponentKey(request.componentKey());
        target.setPermission(request.permission());
        target.setIcon(request.icon());
        target.setSort(request.sort());
        target.setVisible(toVisible(request.visible()));
        target.setStatus(request.status());
        target.setRemark(request.remark());
        menuMapper.updateById(target);
        return toDetailResponse(target);
    }

    public void delete(Long id) {
        requireMenu(id);
        if (menuMapper.countChildren(id) > 0) {
            throw validationError("Menu has child menus and cannot be deleted");
        }
        if (menuMapper.countRoleAssignments(id) > 0) {
            throw validationError("Menu is assigned to roles and cannot be deleted");
        }
        transactionTemplate.executeWithoutResult(status -> {
            UpdateWrapper<SysMenuEntity> clears = new UpdateWrapper<SysMenuEntity>()
                    .eq("id", id)
                    .set("route_path", null)
                    .set("permission", null);
            menuMapper.update(null, clears);
            menuMapper.deleteById(id);
        });
    }

    private void requireValidMenuShape(
            Integer type,
            String routePath,
            String componentKey,
            String permission,
            Long excludingId
    ) {
        if (type == null || type != 1 && type != 2 && type != 3) {
            throw validationError("Menu type must be 1, 2, or 3");
        }
        if (type == 1) {
            requireForbidden(routePath, "Type 1 directory cannot have a route path");
            requireForbidden(componentKey, "Type 1 directory cannot have a component key");
            requireForbidden(permission, "Type 1 directory cannot have a permission");
        }
        if (type == 2) {
            if (!StringUtils.hasText(routePath)) {
                throw validationError("Type 2 page requires a route path");
            }
            if (!StringUtils.hasText(componentKey)) {
                throw validationError("Type 2 page requires a component key");
            }
            if (menuMapper.countDuplicateRoutePath(routePath, excludingId) > 0) {
                throw validationError("Route path already exists");
            }
        }
        if (type == 3) {
            requireForbidden(routePath, "Type 3 action cannot have a route path");
            requireForbidden(componentKey, "Type 3 action cannot have a component key");
            if (!StringUtils.hasText(permission)) {
                throw validationError("Type 3 action requires a permission");
            }
        }
        if (StringUtils.hasText(permission)) {
            if (!PermissionCodeValidator.isValid(permission)) {
                throw validationError("Permission must use three lowercase segments");
            }
            if (menuMapper.countDuplicatePermission(permission, excludingId) > 0) {
                throw validationError("Permission already exists");
            }
        }
    }

    private void requireForbidden(String value, String message) {
        if (StringUtils.hasText(value)) {
            throw validationError(message);
        }
    }

    private SysMenuEntity requireParent(Long parentId) {
        if (parentId == null) {
            return null;
        }
        SysMenuEntity parent = menuMapper.selectById(parentId);
        if (parent == null || !Objects.equals(parent.getDeleted(), 0) || !Objects.equals(parent.getStatus(), 1)) {
            throw notFound("Parent menu does not exist or is unavailable");
        }
        return parent;
    }

    private SysMenuEntity requireMenu(Long id) {
        SysMenuEntity menu = menuMapper.selectById(id);
        if (menu == null || !Objects.equals(menu.getDeleted(), 0)) {
            throw notFound("Menu does not exist");
        }
        return menu;
    }

    private void requireAvailableParent(SysMenuEntity target, SysMenuEntity parent) {
        if (parent == null) {
            return;
        }
        if (Objects.equals(target.getId(), parent.getId())) {
            throw validationError("Menu cannot be moved under itself or a descendant");
        }
        if (collectDescendantIds(target.getId()).contains(parent.getId())) {
            throw validationError("Menu cannot be moved under itself or a descendant");
        }
    }

    private Set<Long> collectDescendantIds(Long rootId) {
        Map<Long, List<Long>> childrenByParent = new HashMap<>();
        for (SysMenuEntity menu : menuMapper.selectExistingMenus()) {
            if (menu.getParentId() == null) {
                continue;
            }
            childrenByParent.computeIfAbsent(menu.getParentId(), ignored -> new ArrayList<>())
                    .add(menu.getId());
        }
        Set<Long> descendants = new HashSet<>();
        List<Long> pending = new ArrayList<>(childrenByParent.getOrDefault(rootId, List.of()));
        while (!pending.isEmpty()) {
            Long id = pending.remove(pending.size() - 1);
            if (descendants.add(id)) {
                pending.addAll(childrenByParent.getOrDefault(id, List.of()));
            }
        }
        return descendants;
    }

    private List<MenuDetailResponse> buildDetailTree(List<SysMenuEntity> menus) {
        Map<Long, MenuDetailResponse> nodesById = new LinkedHashMap<>();
        menus.forEach(menu -> nodesById.put(menu.getId(), toDetailResponse(menu)));
        List<MenuDetailResponse> roots = new ArrayList<>();
        for (SysMenuEntity menu : menus) {
            MenuDetailResponse node = nodesById.get(menu.getId());
            MenuDetailResponse parent = menu.getParentId() == null ? null : nodesById.get(menu.getParentId());
            if (parent == null || parent == node) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return List.copyOf(roots);
    }

    private MenuDetailResponse toDetailResponse(SysMenuEntity menu) {
        return new MenuDetailResponse(
                toStringId(menu.getId()),
                toStringId(menu.getParentId()),
                menu.getName(),
                menu.getType(),
                menu.getRoutePath(),
                menu.getComponentKey(),
                menu.getPermission(),
                menu.getIcon(),
                menu.getSort(),
                toBoolean(menu.getVisible()),
                menu.getStatus(),
                menu.getRemark(),
                new ArrayList<>()
        );
    }

    private Long parseId(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw validationError("Menu ID must be numeric");
        }
    }

    private String toStringId(Long id) {
        return id == null ? null : id.toString();
    }

    private Integer toVisible(Boolean visible) {
        return Boolean.TRUE.equals(visible) ? 1 : 0;
    }

    private Boolean toBoolean(Integer visible) {
        return visible != null && visible == 1;
    }

    private BusinessException validationError(String message) {
        return new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, message);
    }

    private BusinessException notFound(String message) {
        return new BusinessException(StandardErrorCode.COMMON_NOT_FOUND, message, 404);
    }
}
