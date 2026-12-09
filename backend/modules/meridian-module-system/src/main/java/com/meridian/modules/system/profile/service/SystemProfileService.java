package com.meridian.modules.system.profile.service;
import com.meridian.modules.system.shared.service.SystemAuthUserLoader;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.meridian.modules.system.profile.dto.PasswordChangeRequest;
import com.meridian.modules.system.profile.dto.ProfileResponse;
import com.meridian.modules.system.profile.dto.ProfileUpdateRequest;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.AuthUser;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemProfileService {
    private final SystemAuthUserLoader authUserLoader;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final ProfileRefreshTokenMapper refreshTokenMapper;
    private final TransactionTemplate transactionTemplate;
    private final PasswordEncoder passwordEncoder;

    public SystemProfileService(
            SystemAuthUserLoader authUserLoader,
            SysUserMapper userMapper,
            SysRoleMapper roleMapper,
            ProfileRefreshTokenMapper refreshTokenMapper,
            TransactionTemplate transactionTemplate,
            PasswordEncoder passwordEncoder
    ) {
        this.authUserLoader = authUserLoader;
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.transactionTemplate = transactionTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    public ProfileResponse getProfile(Long userId) {
        AuthUser authUser = requireActiveUser(userId);
        SysUserEntity user = requireExistingUser(userId);
        return toProfileResponse(user, roleMapper.selectRoleCodes(userId), authUser);
    }

    public ProfileResponse updateProfile(Long userId, ProfileUpdateRequest request) {
        AuthUser authUser = requireActiveUser(userId);
        SysUserEntity currentUser = requireExistingUser(userId);

        UpdateWrapper<SysUserEntity> update = new UpdateWrapper<>();
        update.eq("id", userId)
                .set("nickname", request.nickname())
                .set("email", request.email())
                .set("phone", request.phone())
                .set("updated_by", userId)
                .set("updated_at", LocalDateTime.now());
        int updated = userMapper.update(null, update);
        if (updated != 1) {
            throw userNotFound(userId);
        }

        SysUserEntity updatedUser = copyProfile(currentUser, request);
        return toProfileResponse(updatedUser, roleMapper.selectRoleCodes(userId), authUser);
    }

    public void changePassword(Long userId, PasswordChangeRequest request) {
        AuthUser authUser = requireActiveUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), authUser.passwordHash())) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Current password is incorrect"
            );
        }
        if (request.newPassword().equals(authUser.username())) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "New password must not equal the username"
            );
        }

        transactionTemplate.execute(status -> {
            UpdateWrapper<SysUserEntity> update = new UpdateWrapper<>();
            update.eq("id", userId)
                    .set("password_hash", passwordEncoder.encode(request.newPassword()))
                    .set("updated_by", userId)
                    .set("updated_at", LocalDateTime.now());
            int updated = userMapper.update(null, update);
            if (updated != 1) {
                throw userNotFound(userId);
            }
            refreshTokenMapper.revokeAllByUserId(userId, LocalDateTime.now());
            return null;
        });
    }

    private AuthUser requireActiveUser(Long userId) {
        return authUserLoader.findActiveById(userId)
                .filter(AuthUser::enabled)
                .orElseThrow(() -> new BusinessException(
                        StandardErrorCode.COMMON_NOT_FOUND,
                        "User does not exist: " + userId,
                        404
                ));
    }

    private SysUserEntity requireExistingUser(Long userId) {
        return Optional.ofNullable(userMapper.selectAnyStatusById(userId))
                .orElseThrow(() -> userNotFound(userId));
    }

    private BusinessException userNotFound(Long userId) {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "User does not exist: " + userId,
                404
        );
    }

    private SysUserEntity copyProfile(SysUserEntity currentUser, ProfileUpdateRequest request) {
        SysUserEntity updatedUser = new SysUserEntity();
        updatedUser.setId(currentUser.getId());
        updatedUser.setUsername(currentUser.getUsername());
        updatedUser.setPasswordHash(currentUser.getPasswordHash());
        updatedUser.setNickname(request.nickname());
        updatedUser.setEmail(request.email());
        updatedUser.setPhone(request.phone());
        updatedUser.setOrgId(currentUser.getOrgId());
        updatedUser.setStatus(currentUser.getStatus());
        return updatedUser;
    }

    private ProfileResponse toProfileResponse(
            SysUserEntity user,
            List<String> roles,
            AuthUser authUser
    ) {
        return new ProfileResponse(
                String.valueOf(user.getId()),
                authUser.username(),
                user.getNickname(),
                user.getEmail(),
                user.getPhone(),
                List.copyOf(roles)
        );
    }
}
