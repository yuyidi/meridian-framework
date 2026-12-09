package com.meridian.modules.system.shared.service;

import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;

import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class SystemAuthUserLoader implements AuthUserLoader {

    private final SysUserMapper userMapper;

    public SystemAuthUserLoader(SysUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public Optional<AuthUser> findByUsername(String username) {
        return Optional.ofNullable(userMapper.selectActiveOrDisabledByUsername(username))
                .map(this::toAuthUser);
    }

    @Override
    public Optional<AuthUser> findByUsernameForLogin(String username) {
        return Optional.ofNullable(userMapper.selectActiveOrDisabledByUsernameForLogin(username))
                .map(this::toAuthUser);
    }

    @Override
    public Optional<AuthUser> findActiveById(Long userId) {
        return Optional.ofNullable(userMapper.selectAnyStatusById(userId))
                .filter(user -> isActive(user.getStatus()))
                .map(this::toAuthUser);
    }

    private AuthUser toAuthUser(SysUserEntity user) {
        return new AuthUser(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                user.getNickname(),
                isActive(user.getStatus())
        );
    }

    private boolean isActive(Integer status) {
        return status != null && status == 1;
    }
}
