package com.meridian.modules.system.role.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.meridian.modules.system.role.dto.RoleCreateRequest;
import com.meridian.modules.system.role.dto.RoleDetailResponse;
import com.meridian.modules.system.role.dto.RoleUpdateRequest;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemRoleAdminService {

    static final Set<String> BUILT_IN_ROLE_CODES = Set.of("SUPER_ADMIN", "SYSTEM_ADMIN", "USER");
    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";
    private static final Set<DataScope> SUPPORTED_DATA_SCOPES = EnumSet.of(
            DataScope.ALL, DataScope.ORG_AND_CHILDREN, DataScope.ORG_ONLY, DataScope.SELF);
    private static final int MAX_CODE_LENGTH = 64;

    private final SysRoleMapper roleMapper;
    private final TransactionTemplate transactionTemplate;

    public SystemRoleAdminService(SysRoleMapper roleMapper, TransactionTemplate transactionTemplate) {
        this.roleMapper = roleMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public List<RoleDetailResponse> listRoles() {
        return roleMapper.selectList(new QueryWrapper<SysRoleEntity>().orderByAsc("id")).stream()
                .map(this::toDetailResponse)
                .toList();
    }

    public RoleDetailResponse create(RoleCreateRequest request) {
        requireSupportedStatus(request.status());
        if (roleMapper.countDuplicateCode(request.code(), null) > 0) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Role code already exists: " + request.code()
            );
        }

        SysRoleEntity role = new SysRoleEntity();
        role.setId(IdWorker.getId());
        role.setName(request.name());
        role.setCode(request.code());
        role.setDescription(request.description());
        role.setStatus(request.status());
        DataScope dataScope = resolveDataScope(request.dataScope());
        role.setDataScope(dataScope.getCode());
        role.setCreatedAt(LocalDateTime.now());
        role.setDeleted(0);
        roleMapper.insert(role);
        return toDetailResponse(role);
    }

    public RoleDetailResponse update(Long id, RoleUpdateRequest request) {
        SysRoleEntity role = requireRole(id);
        requireSupportedStatus(request.status());
        if (SUPER_ADMIN_ROLE_CODE.equals(role.getCode())) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "SUPER_ADMIN role cannot be updated"
            );
        }
        if (Objects.equals(request.status(), 0)
                && roleMapper.countActiveAssignedUsers(id) > 0) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Role is assigned to active users and cannot be disabled"
            );
        }

        role.setName(request.name());
        role.setDescription(request.description());
        role.setStatus(request.status());
        DataScope dataScope = request.dataScope() == null
                ? toDataScope(role.getDataScope())
                : resolveDataScope(request.dataScope());
        role.setDataScope(dataScope.getCode());
        UpdateWrapper<SysRoleEntity> changes = new UpdateWrapper<SysRoleEntity>()
                .eq("id", id)
                .set("name", request.name())
                .set("description", request.description())
                .set("status", request.status())
                .set("data_scope", dataScope.getCode());
        roleMapper.update(null, changes);
        return toDetailResponse(role);
    }

    public void delete(Long id) {
        SysRoleEntity role = requireRole(id);
        if (BUILT_IN_ROLE_CODES.contains(role.getCode())) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Role is built-in and cannot be deleted: " + role.getCode()
            );
        }
        if (roleMapper.countActiveAssignedUsers(id) > 0) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Role is assigned to active users and cannot be deleted"
            );
        }

        transactionTemplate.executeWithoutResult(status -> {
            roleMapper.deleteMenuLinks(id);
            roleMapper.deleteRoleWithTombstonedCode(
                    id, tombstoneCode(id, role.getCode()), role.getCode());
        });
    }

    static String tombstoneCode(Long id, String originalCode) {
        String raw = "DEL_" + id + "_" + originalCode;
        return raw.length() <= MAX_CODE_LENGTH ? raw : raw.substring(0, MAX_CODE_LENGTH);
    }

    private SysRoleEntity requireRole(Long id) {
        SysRoleEntity role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_NOT_FOUND,
                    "Role does not exist: " + id,
                    404
            );
        }
        return role;
    }

    private void requireSupportedStatus(Integer status) {
        if (status == null || status != 0 && status != 1) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Role status must be 0 or 1"
            );
        }
    }

    private RoleDetailResponse toDetailResponse(SysRoleEntity role) {
        return new RoleDetailResponse(
                String.valueOf(role.getId()),
                role.getName(),
                role.getCode(),
                role.getDescription(),
                role.getStatus(),
                toDataScope(role.getDataScope()),
                role.getCreatedAt()
        );
    }

    private DataScope toDataScope(Integer dataScope) {
        try {
            return DataScope.fromCode(dataScope);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    exception.getMessage()
            );
        }
    }

    private DataScope resolveDataScope(DataScope dataScope) {
        if (dataScope == null) {
            return DataScope.SELF;
        }
        if (!SUPPORTED_DATA_SCOPES.contains(dataScope)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Role data scope must be ALL, ORG_AND_CHILDREN, ORG_ONLY, or SELF"
            );
        }
        return dataScope;
    }
}
