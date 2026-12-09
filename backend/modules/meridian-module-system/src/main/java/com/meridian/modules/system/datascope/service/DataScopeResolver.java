package com.meridian.modules.system.datascope.service;

import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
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
                    "Current user has no organization",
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
