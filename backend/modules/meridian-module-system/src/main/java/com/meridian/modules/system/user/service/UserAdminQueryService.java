package com.meridian.modules.system.user.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageRequest;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.dto.UserRolesResponse;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import com.meridian.platform.core.result.PageResult;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserAdminQueryService {
    private final UserAdminValidator validator;
    private final UserAdminAssembler assembler;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    public UserAdminQueryService(
            UserAdminValidator validator,
            UserAdminAssembler assembler,
            SysUserMapper userMapper,
            SysUserRoleMapper userRoleMapper
    ) {
        this.validator = validator;
        this.assembler = assembler;
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
    }

    public UserDetailResponse detail(Long userId) {
        var scope = validator.currentDataScope();
        SysUserEntity user = validator.requireExistingUser(userId);
        validator.requireUserInScope(scope, user);
        return assembler.toDetailResponse(user);
    }

    public PageResult<UserPageResponse> pageUsers(UserPageRequest request) {
        var scope = validator.currentDataScope();
        String keyword = normalizeKeyword(request.keyword());
        Page<SysUserEntity> page = new Page<>(request.normalizedPage(), request.normalizedSize());
        IPage<SysUserEntity> result = userMapper.selectAdministrationUsers(
                page,
                keyword,
                request.status(),
                scope
        );
        List<UserPageResponse> responses = result.getRecords().stream()
                .map(assembler::toPageResponse)
                .toList();
        return PageResult.of(
                responses,
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    public UserRolesResponse getUserRoles(Long userId) {
        var scope = validator.currentDataScope();
        SysUserEntity targetUser = validator.requireActiveUser(userId);
        validator.requireUserInScope(scope, targetUser);
        List<String> roleIds = userRoleMapper.selectRoleIdsByUserId(userId).stream()
                .map(String::valueOf)
                .toList();
        return new UserRolesResponse(String.valueOf(userId), roleIds);
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String normalized = keyword.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
