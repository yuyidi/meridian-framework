package com.meridian.modules.system.user.service;

import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class UserAdminAssemblerTest {
    private SysUserRoleMapper userRoleMapper;
    private SysRoleMapper roleMapper;
    private SysOrgMapper orgMapper;
    private UserAdminAssembler assembler;

    @BeforeEach
    void setUp() {
        userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
        roleMapper = Mockito.mock(SysRoleMapper.class);
        orgMapper = Mockito.mock(SysOrgMapper.class);
        assembler = new UserAdminAssembler(userRoleMapper, roleMapper, orgMapper);
    }

    @Test
    void mapsUsersToDetailAndPageResponsesWithoutChangingUnderlyingEntities() {
        SysUserEntity user = user();
        SysOrgEntity organization = organization();
        SysRoleEntity role = role();
        when(userRoleMapper.selectRoleIdsByUserId(60L)).thenReturn(List.of(2L));
        when(roleMapper.selectActiveRolesByIds(Set.of(2L))).thenReturn(List.of(role));
        when(orgMapper.selectById(7L)).thenReturn(organization);
        LocalDateTime createdAt = LocalDateTime.of(2026, 11, 23, 9, 30);

        UserDetailResponse detail = assembler.toDetailResponse(user);
        UserPageResponse page = assembler.toPageResponse(user);

        assertThat(detail).isEqualTo(new UserDetailResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                "Operations",
                1,
                List.of("2"),
                List.of("Operator"),
                null,
                createdAt,
                "Detail"
        ));
        assertThat(page).isEqualTo(new UserPageResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                1,
                createdAt
        ));
        assertThat(user.getEmail()).isEqualTo("alice@example.com");
        assertThat(user.getPhone()).isEqualTo("13800000000");
    }

    private SysUserEntity user() {
        SysUserEntity user = new SysUserEntity();
        user.setId(60L);
        user.setUsername("alice");
        user.setNickname("Alice");
        user.setEmail("alice@example.com");
        user.setPhone("13800000000");
        user.setOrgId(7L);
        user.setStatus(1);
        user.setDeleted(0);
        user.setCreatedAt(LocalDateTime.of(2026, 11, 23, 9, 30));
        user.setRemark("Detail");
        return user;
    }

    private SysOrgEntity organization() {
        SysOrgEntity organization = new SysOrgEntity();
        organization.setId(7L);
        organization.setName("Operations");
        organization.setStatus(1);
        organization.setDeleted(0);
        return organization;
    }

    private SysRoleEntity role() {
        SysRoleEntity role = new SysRoleEntity();
        role.setId(2L);
        role.setName("Operator");
        role.setCode("OPERATOR");
        role.setStatus(1);
        role.setDeleted(0);
        return role;
    }
}
