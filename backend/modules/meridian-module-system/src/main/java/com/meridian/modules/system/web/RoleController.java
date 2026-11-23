package com.meridian.modules.system.web;

import com.meridian.modules.system.dto.RoleMenuAssignRequest;
import com.meridian.modules.system.dto.RoleMenuResponse;
import com.meridian.modules.system.dto.RoleSummaryResponse;
import com.meridian.modules.system.service.SystemRoleService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.RequirePermission;
import jakarta.validation.Valid;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class RoleController {
    private final SystemRoleService roleService;

    public RoleController(SystemRoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping("/roles")
    @RequirePermission("system:role:list")
    public Result<List<RoleSummaryResponse>> listRoles() {
        return Result.success(roleService.listRoles());
    }

    @GetMapping("/roles/{roleId}/menus")
    @RequirePermission("system:role:assign-menu")
    public Result<RoleMenuResponse> getRoleMenus(@PathVariable Long roleId) {
        return Result.success(roleService.getRoleMenus(roleId));
    }

    @PutMapping("/roles/{roleId}/menus")
    @RequirePermission("system:role:assign-menu")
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
