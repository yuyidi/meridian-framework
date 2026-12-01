package com.meridian.modules.system.service;

import com.meridian.modules.system.entity.SysOrgEntity;
import com.meridian.modules.system.mapper.SysOrgMapper;
import com.meridian.modules.system.mapper.SysRoleMapper;
import com.meridian.modules.system.model.DataScope;
import com.meridian.modules.system.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import org.springframework.stereotype.Service;

import java.util.Comparator;

@Service
public class DataScopeResolver {

    private static final Comparator<DataScope> BROADEST_SCOPE =
            Comparator.comparingInt(DataScope::getCode);

    private final SysRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;

    public DataScopeResolver(SysRoleMapper roleMapper, SysOrgMapper orgMapper) {
        this.roleMapper = roleMapper;
        this.orgMapper = orgMapper;
    }

    public DataScopeContext resolve(Long userId) {
        DataScope scope = roleMapper.selectActiveDataScopes(userId).stream()
                .map(DataScope::fromCode)
                .min(BROADEST_SCOPE)
                .orElse(DataScope.SELF);

        SysOrgEntity organization = orgMapper.selectActiveUserOrganization(userId);
        if (requiresOrganization(scope) && (organization == null || organization.getId() == null)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "A current organization is required for data scope " + scope,
                    BusinessException.DEFAULT_STATUS
            );
        }

        Long orgId = organization == null ? null : organization.getId();
        String orgPath = organization == null ? null : organization.getPath();
        return new DataScopeContext(userId, orgId, orgPath, scope);
    }

    private boolean requiresOrganization(DataScope scope) {
        return scope == DataScope.ORG_AND_CHILDREN || scope == DataScope.ORG_ONLY;
    }
}
