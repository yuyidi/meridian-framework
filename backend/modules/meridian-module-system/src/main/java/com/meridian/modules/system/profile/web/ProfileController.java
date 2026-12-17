package com.meridian.modules.system.profile.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.profile.dto.PasswordChangeRequest;
import com.meridian.modules.system.profile.dto.ProfileResponse;
import com.meridian.modules.system.profile.dto.ProfileUpdateRequest;
import com.meridian.modules.system.profile.service.SystemProfileService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
public class ProfileController {
    private final SystemProfileService profileService;

    public ProfileController(SystemProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/profile")
    @PreAuthorize("hasAuthority('PERMISSION_profile:self:view')")
    public Result<ProfileResponse> profile() {
        return Result.success(profileService.getProfile(currentUserId()));
    }

    @PutMapping("/profile")
    @PreAuthorize("hasAuthority('PERMISSION_profile:self:update')")
    @OperationLog(module = "个人中心", action = "更新资料")
    public Result<ProfileResponse> update(@Valid @RequestBody ProfileUpdateRequest request) {
        return Result.success(profileService.updateProfile(currentUserId(), request));
    }

    @PatchMapping("/password")
    @PreAuthorize("hasAuthority('PERMISSION_profile:self:change-password')")
    @OperationLog(module = "个人中心", action = "修改密码")
    public Result<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request) {
        profileService.changePassword(currentUserId(), request);
        return Result.success();
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken token) || !authentication.isAuthenticated()) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_UNAUTHORIZED,
                    "Authentication required",
                    401
            );
        }
        return token.getPrincipal().userId();
    }
}
