package com.meridian.modules.system.web;

import com.meridian.modules.system.dto.UserPageRequest;
import com.meridian.modules.system.dto.UserPageResponse;
import com.meridian.modules.system.dto.UserRoleAssignRequest;
import com.meridian.modules.system.dto.UserRolesResponse;
import com.meridian.modules.system.service.SystemUserAdminService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.RequirePermission;
import jakarta.validation.Valid;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class UserAdminController {
    private final SystemUserAdminService userAdminService;

    public UserAdminController(SystemUserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping("/users")
    @RequirePermission("system:user:list")
    public Result<PageResult<UserPageResponse>> pageUsers(UserPageRequest request) {
        return Result.success(userAdminService.pageUsers(request));
    }

    @GetMapping("/users/{userId}/roles")
    @RequirePermission("system:user:assign-role")
    public Result<UserRolesResponse> getUserRoles(@PathVariable Long userId) {
        return Result.success(userAdminService.getUserRoles(userId));
    }

    @PutMapping("/users/{userId}/roles")
    @RequirePermission("system:user:assign-role")
    public Result<Void> assignUserRoles(
            @PathVariable Long userId,
            @Valid @RequestBody UserRoleAssignRequest request
    ) {
        userAdminService.assignUserRoles(userId, parseRoleIds(request.roleIds()));
        return Result.success();
    }

    private Set<Long> parseRoleIds(Set<String> roleIds) {
        Set<Long> parsedRoleIds = new LinkedHashSet<>();
        for (String roleId : roleIds) {
            try {
                parsedRoleIds.add(Long.valueOf(roleId));
            } catch (NumberFormatException exception) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "Role ID must be a valid numeric string: " + roleId
                );
            }
        }
        return parsedRoleIds;
    }
}
