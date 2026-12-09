package com.meridian.modules.system.datascope.service;

import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class DataScopeGuard {
    public void requireUserInScope(
            DataScopeContext scope,
            SysUserEntity targetUser,
            SysOrgEntity targetOrganization
    ) {
        switch (scope.scope()) {
            case ALL -> {
                return;
            }
            case ORG_AND_CHILDREN -> requirePathPrefix(scope, targetOrganization);
            case ORG_ONLY -> requireEqualOrganization(scope, targetUser.getOrgId());
            case SELF -> requireSameUser(scope, targetUser.getId());
        }
    }

    public void requireOrganizationInScope(DataScopeContext scope, SysOrgEntity targetOrganization) {
        switch (scope.scope()) {
            case ALL -> {
                return;
            }
            case ORG_AND_CHILDREN -> requirePathPrefix(scope, targetOrganization);
            case ORG_ONLY, SELF -> {
                requireOrganizationTarget(targetOrganization);
                requireEqualOrganization(scope, targetOrganization.getId());
            }
        }
    }

    private void requireOrganizationTarget(SysOrgEntity targetOrganization) {
        if (targetOrganization == null || targetOrganization.getId() == null) {
            throw outsideScope();
        }
    }

    private void requirePathPrefix(DataScopeContext scope, SysOrgEntity targetOrganization) {
        if (scope.orgPath() == null
                || targetOrganization == null
                || targetOrganization.getPath() == null
                || !targetOrganization.getPath().startsWith(scope.orgPath())) {
            throw outsideScope();
        }
    }

    private void requireEqualOrganization(DataScopeContext scope, Long targetOrganizationId) {
        if (!Objects.equals(scope.orgId(), targetOrganizationId)) {
            throw outsideScope();
        }
    }

    private void requireSameUser(DataScopeContext scope, Long targetUserId) {
        if (!Objects.equals(scope.userId(), targetUserId)) {
            throw outsideScope();
        }
    }

    private BusinessException outsideScope() {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "Data not found",
                404
        );
    }
}
