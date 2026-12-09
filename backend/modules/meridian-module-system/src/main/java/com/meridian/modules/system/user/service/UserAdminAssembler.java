package com.meridian.modules.system.user.service;

import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UserAdminAssembler {
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;

    public UserAdminAssembler(
            SysUserRoleMapper userRoleMapper,
            SysRoleMapper roleMapper,
            SysOrgMapper orgMapper
    ) {
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.orgMapper = orgMapper;
    }

    public UserDetailResponse toDetailResponse(SysUserEntity user) {
        List<String> roleIds = userRoleMapper.selectRoleIdsByUserId(user.getId()).stream()
                .map(String::valueOf)
                .toList();
        LinkedHashSet<Long> roleIdsAsLongs = roleIds.stream()
                .map(Long::valueOf)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new UserDetailResponse(
                String.valueOf(user.getId()),
                user.getUsername(),
                user.getNickname(),
                maskEmail(user.getEmail()),
                maskPhone(user.getPhone()),
                user.getOrgId() == null ? null : String.valueOf(user.getOrgId()),
                user.getOrgId() == null ? null : requireOrgName(user.getOrgId()),
                user.getStatus(),
                roleIds,
                toRoleNames(roleIdsAsLongs),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getRemark()
        );
    }

    public UserPageResponse toPageResponse(SysUserEntity user) {
        return new UserPageResponse(
                String.valueOf(user.getId()),
                user.getUsername(),
                user.getNickname(),
                maskEmail(user.getEmail()),
                maskPhone(user.getPhone()),
                user.getOrgId() == null ? null : String.valueOf(user.getOrgId()),
                user.getStatus(),
                user.getCreatedAt()
        );
    }

    private String requireOrgName(Long orgId) {
        SysOrgEntity org = orgMapper.selectById(orgId);
        return org != null && Objects.equals(org.getStatus(), 1) ? org.getName() : null;
    }

    private List<String> toRoleNames(Set<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectActiveRolesByIds(roleIds).stream()
                .map(SysRoleEntity::getName)
                .toList();
    }

    private String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int domainDelimiter = email.lastIndexOf('@');
        if (domainDelimiter <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(domainDelimiter);
    }

    private String maskPhone(String phone) {
        if (phone == null) {
            return null;
        }
        long digitCount = phone.chars().filter(Character::isDigit).count();
        if (digitCount < 8) {
            return phone.charAt(0) + "*".repeat(Math.max(0, phone.length() - 1));
        }

        StringBuilder masked = new StringBuilder();
        int digitPosition = 0;
        int digitsToMask = (int) digitCount - 7;
        for (int index = 0; index < phone.length(); index++) {
            char character = phone.charAt(index);
            if (!Character.isDigit(character)) {
                continue;
            }
            if (digitPosition < 3 || digitPosition >= 3 + digitsToMask) {
                masked.append(character);
            } else {
                masked.append('*');
            }
            digitPosition++;
        }
        return masked.toString();
    }
}
