package com.meridian.modules.system.role.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.role.dto.RoleCreateRequest;
import com.meridian.modules.system.role.dto.RoleDetailResponse;
import com.meridian.modules.system.role.dto.RoleMenuAssignRequest;
import com.meridian.modules.system.role.dto.RoleMenuResponse;
import com.meridian.modules.system.role.dto.RoleSummaryResponse;
import com.meridian.modules.system.role.dto.RoleUpdateRequest;
import com.meridian.modules.system.role.service.SystemRoleAdminService;
import com.meridian.modules.system.role.service.SystemRoleService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class RoleController {
    private final SystemRoleService roleService;
    private final SystemRoleAdminService roleAdminService;

    public RoleController(
            SystemRoleService roleService,
            SystemRoleAdminService roleAdminService
    ) {
        this.roleService = roleService;
        this.roleAdminService = roleAdminService;
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('PERMISSION_system:role:list')")
    public Result<List<RoleSummaryResponse>> listRoles() {
        return Result.success(roleService.listRoles());
    }

    @OperationLog(module = "角色管理", action = "创建角色")
    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('PERMISSION_system:role:create')")
    public Result<RoleDetailResponse> create(@Valid @RequestBody RoleCreateRequest request) {
        return Result.success(roleAdminService.create(request));
    }

    @OperationLog(module = "角色管理", action = "更新角色")
    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:role:update')")
    public Result<RoleDetailResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody RoleUpdateRequest request
    ) {
        return Result.success(roleAdminService.update(id, request));
    }

    @OperationLog(module = "角色管理", action = "删除角色")
    @DeleteMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:role:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        roleAdminService.delete(id);
        return Result.success();
    }

    @GetMapping("/roles/{roleId}/menus")
    @PreAuthorize("hasAuthority('PERMISSION_system:role:assign-menu')")
    public Result<RoleMenuResponse> getRoleMenus(@PathVariable Long roleId) {
        return Result.success(roleService.getRoleMenus(roleId));
    }

    @OperationLog(module = "角色管理", action = "分配菜单")
    @PutMapping("/roles/{roleId}/menus")
    @PreAuthorize("hasAuthority('PERMISSION_system:role:assign-menu')")
    public Result<Void> assignRoleMenus(
            @PathVariable Long roleId,
            @Valid @RequestBody RoleMenuAssignRequest request
    ) {
        roleService.assignRoleMenus(roleId, parseMenuIds(request.menuIds()));
        return Result.success();
    }

    private Set<Long> parseMenuIds(Set<String> menuIds) {
        Set<Long> parsedMenuIds = new LinkedHashSet<>();
        for (String menuId : menuIds) {
            try {
                parsedMenuIds.add(Long.valueOf(menuId));
            } catch (NumberFormatException exception) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "Menu ID must be a valid numeric string: " + menuId
                );
            }
        }
        return parsedMenuIds;
    }
}
