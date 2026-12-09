package com.meridian.modules.system.user.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.user.dto.UserCreateRequest;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageRequest;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.dto.UserRoleAssignRequest;
import com.meridian.modules.system.user.dto.UserResetPasswordRequest;
import com.meridian.modules.system.user.dto.UserRolesResponse;
import com.meridian.modules.system.user.dto.UserStatusRequest;
import com.meridian.modules.system.user.dto.UserUpdateRequest;
import com.meridian.modules.system.user.service.SystemUserAdminService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
    @PreAuthorize("hasAuthority('PERMISSION_system:user:list')")
    public Result<PageResult<UserPageResponse>> pageUsers(UserPageRequest request) {
        return Result.success(userAdminService.pageUsers(request));
    }

    @GetMapping("/users/{userId}/roles")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:assign-role')")
    public Result<UserRolesResponse> getUserRoles(@PathVariable Long userId) {
        return Result.success(userAdminService.getUserRoles(userId));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:list')")
    public Result<UserDetailResponse> detail(@PathVariable Long id) {
        return Result.success(userAdminService.detail(id));
    }

    @OperationLog(module = "用户管理", action = "创建用户")
    @PostMapping("/users")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:create')")
    public Result<UserDetailResponse> create(@Valid @RequestBody UserCreateRequest request) {
        return Result.success(userAdminService.create(request));
    }

    @OperationLog(module = "用户管理", action = "更新用户")
    @PutMapping("/users/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:update')")
    public Result<UserDetailResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UserUpdateRequest request
    ) {
        return Result.success(userAdminService.update(id, request));
    }

    @OperationLog(module = "用户管理", action = "删除用户")
    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        userAdminService.delete(id);
        return Result.success();
    }

    @OperationLog(module = "用户管理", action = "修改状态")
    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:update')")
    public Result<Void> changeStatus(
            @PathVariable Long id,
            @Valid @RequestBody UserStatusRequest request
    ) {
        userAdminService.changeStatus(id, request);
        return Result.success();
    }

    @OperationLog(module = "用户管理", action = "重置密码")
    @PatchMapping("/users/{id}/password")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:reset-password')")
    public Result<Void> resetPassword(
            @PathVariable Long id,
            @Valid @RequestBody UserResetPasswordRequest request
    ) {
        userAdminService.resetPassword(id, request);
        return Result.success();
    }

    @OperationLog(module = "用户管理", action = "分配角色")
    @PutMapping("/users/{userId}/roles")
    @PreAuthorize("hasAuthority('PERMISSION_system:user:assign-role')")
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
