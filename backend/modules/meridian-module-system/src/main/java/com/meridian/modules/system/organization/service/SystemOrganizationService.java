package com.meridian.modules.system.organization.service;
import com.meridian.modules.system.datascope.service.DataScopeGuard;
import com.meridian.modules.system.datascope.service.DataScopeResolver;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.meridian.modules.system.organization.dto.OrgCreateRequest;
import com.meridian.modules.system.organization.dto.OrgDetailResponse;
import com.meridian.modules.system.organization.dto.OrgTreeResponse;
import com.meridian.modules.system.organization.dto.OrgUpdateRequest;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemOrganizationService {
    private static final Long BUILT_IN_ROOT_ID = 1L;

    private final SysOrgMapper orgMapper;
    private final DataScopeResolver dataScopeResolver;
    private final DataScopeGuard dataScopeGuard;
    private final TransactionTemplate transactionTemplate;

    public SystemOrganizationService(
            SysOrgMapper orgMapper,
            DataScopeResolver dataScopeResolver,
            DataScopeGuard dataScopeGuard,
            TransactionTemplate transactionTemplate
    ) {
        this.orgMapper = orgMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.dataScopeGuard = dataScopeGuard;
        this.transactionTemplate = transactionTemplate;
    }

    public List<OrgTreeResponse> listTree() {
        DataScopeContext scope = currentDataScope();
        List<SysOrgEntity> organizations = orgMapper.selectAllInScope(scope).stream()
                .sorted(Comparator
                        .comparing(SysOrgEntity::getSort, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysOrgEntity::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        Map<Long, OrgTreeResponse> nodesById = new LinkedHashMap<>();
        organizations.forEach(organization ->
                nodesById.put(organization.getId(), toTreeResponse(organization)));

        List<OrgTreeResponse> roots = new ArrayList<>();
        for (SysOrgEntity organization : organizations) {
            OrgTreeResponse node = nodesById.get(organization.getId());
            OrgTreeResponse parent = organization.getParentId() == null
                    ? null
                    : nodesById.get(organization.getParentId());
            if (parent == null || parent == node) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return List.copyOf(roots);
    }

    public OrgDetailResponse create(OrgCreateRequest request) {
        DataScopeContext scope = currentDataScope();
        Long parentId = parseParentId(request.parentId());
        SysOrgEntity parent = selectParent(parentId);
        dataScopeGuard.requireOrganizationInScope(scope, parent);
        requireParentAvailable(parentId, parent);
        requireUniqueName(request.name(), parentId, null);

        SysOrgEntity organization = new SysOrgEntity();
        organization.setId(IdWorker.getId());
        organization.setParentId(parentId);
        organization.setName(request.name());
        organization.setPath(buildPath(parent, organization.getId()));
        organization.setSort(request.sort());
        organization.setStatus(request.status());
        organization.setRemark(request.remark());
        organization.setDeleted(0);
        orgMapper.insert(organization);
        return toDetailResponse(organization);
    }

    public OrgDetailResponse update(Long id, OrgUpdateRequest request) {
        DataScopeContext scope = currentDataScope();
        SysOrgEntity target = requireOrganization(id);
        dataScopeGuard.requireOrganizationInScope(scope, target);
        Long parentId = parseParentId(request.parentId());
        boolean parentChanged = !Objects.equals(parentId, target.getParentId());

        SysOrgEntity parent = null;
        if (parentChanged) {
            parent = selectParent(parentId);
            dataScopeGuard.requireOrganizationInScope(scope, parent);
            requireParentAvailable(parentId, parent);
            requireAvailableParent(target, parent);
        }
        requireUniqueName(request.name(), parentId, id);

        String oldPath = target.getPath();
        String newPath = parentChanged ? buildPath(parent, target.getId()) : oldPath;
        transactionTemplate.executeWithoutResult(status -> {
            target.setParentId(parentId);
            target.setName(request.name());
            target.setPath(newPath);
            target.setSort(request.sort());
            target.setStatus(request.status());
            target.setRemark(request.remark());
            updateOrganizationColumns(
                    id,
                    parentId,
                    request.name(),
                    newPath,
                    request.sort(),
                    request.status(),
                    request.remark()
            );
            if (!Objects.equals(oldPath, newPath)) {
                rebuildDescendantPaths(id, oldPath, newPath);
            }
        });
        return toDetailResponse(target);
    }

    public void delete(Long id) {
        DataScopeContext scope = currentDataScope();
        SysOrgEntity target = requireOrganization(id);
        dataScopeGuard.requireOrganizationInScope(scope, target);
        if (Objects.equals(id, BUILT_IN_ROOT_ID)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Built-in root organization cannot be deleted"
            );
        }
        boolean hasActiveChild = orgMapper.selectByParentId(id).stream()
                .anyMatch(child -> Objects.equals(child.getStatus(), 1));
        if (hasActiveChild) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Organization has child records"
            );
        }
        if (orgMapper.countActiveUsers(id) > 0) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Organization has active user records"
            );
        }

        orgMapper.deleteById(id);
    }

    private DataScopeContext currentDataScope() {
        return dataScopeResolver.resolve(currentUserId());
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

    private SysOrgEntity requireOrganization(Long id) {
        SysOrgEntity organization = orgMapper.selectById(id);
        if (organization == null || !Objects.equals(organization.getDeleted(), 0)) {
            throw notFound(id);
        }
        return organization;
    }

    private SysOrgEntity selectParent(Long parentId) {
        return parentId == null ? null : orgMapper.selectById(parentId);
    }

    private void requireParentAvailable(Long parentId, SysOrgEntity parent) {
        if (parentId == null) {
            return;
        }
        if (parent == null
                || !Objects.equals(parent.getDeleted(), 0)
                || !Objects.equals(parent.getStatus(), 1)) {
            throw parentNotFound(parentId);
        }
    }

    private void requireAvailableParent(SysOrgEntity target, SysOrgEntity parent) {
        if (parent == null) {
            return;
        }
        if (Objects.equals(target.getId(), parent.getId())
                || isDescendant(target, parent)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Organization cannot be moved under itself or a descendant"
            );
        }
    }

    private boolean isDescendant(SysOrgEntity target, SysOrgEntity candidate) {
        String targetPath = target.getPath();
        String candidatePath = candidate.getPath();
        return targetPath != null
                && candidatePath != null
                && candidatePath.startsWith(targetPath);
    }

    private void requireUniqueName(String name, Long parentId, Long excludedId) {
        List<SysOrgEntity> siblings = parentId == null
                ? orgMapper.selectAll()
                : orgMapper.selectByParentId(parentId);
        boolean duplicate = siblings.stream()
                .filter(sibling -> !Objects.equals(sibling.getId(), excludedId))
                .filter(sibling -> Objects.equals(sibling.getDeleted(), 0))
                .filter(sibling -> Objects.equals(sibling.getParentId(), parentId))
                .anyMatch(sibling -> Objects.equals(sibling.getName(), name));
        if (duplicate) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Organization name already exists under this parent"
            );
        }
    }

    private void updateOrganizationColumns(
            Long id,
            Long parentId,
            String name,
            String path,
            Integer sort,
            Integer status,
            String remark
    ) {
        UpdateWrapper<SysOrgEntity> updates = new UpdateWrapper<SysOrgEntity>()
                .eq("id", id)
                .set("parent_id", parentId)
                .set("name", name)
                .set("path", path)
                .set("sort", sort)
                .set("status", status)
                .set("remark", remark);
        orgMapper.update(null, updates);
    }

    private void rebuildDescendantPaths(Long targetId, String oldPath, String newPath) {
        if (oldPath == null || newPath == null) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_SYSTEM_ERROR,
                    "Organization path cannot be rebuilt"
            );
        }
        orgMapper.selectAll().stream()
                .filter(organization -> !Objects.equals(organization.getId(), targetId))
                .filter(organization -> organization.getPath() != null
                        && organization.getPath().startsWith(oldPath))
                .forEach(organization -> {
                    String descendantSuffix = organization.getPath().substring(oldPath.length());
                    organization.setPath(newPath + descendantSuffix);
                    orgMapper.updateById(organization);
                });
    }

    private String buildPath(SysOrgEntity parent, Long id) {
        String parentPath = parent == null ? "/" : parent.getPath();
        return parentPath + id + "/";
    }

    private Long parseParentId(String parentId) {
        if (parentId == null || parentId.isBlank()) {
            return null;
        }
        try {
            Long parsed = Long.valueOf(parentId);
            if (parsed <= 0) {
                throw new NumberFormatException();
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Parent organization ID must be a positive integer"
            );
        }
    }

    private BusinessException parentNotFound(Long id) {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "Parent organization does not exist or is unavailable: " + id,
                404
        );
    }

    private BusinessException notFound(Long id) {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "Organization does not exist or is unavailable: " + id,
                404
        );
    }

    private OrgTreeResponse toTreeResponse(SysOrgEntity organization) {
        return new OrgTreeResponse(
                toStringId(organization.getId()),
                toStringId(organization.getParentId()),
                organization.getName(),
                organization.getPath(),
                organization.getSort(),
                organization.getStatus(),
                new ArrayList<>()
        );
    }

    private OrgDetailResponse toDetailResponse(SysOrgEntity organization) {
        return new OrgDetailResponse(
                toStringId(organization.getId()),
                toStringId(organization.getParentId()),
                organization.getName(),
                organization.getPath(),
                organization.getSort(),
                organization.getStatus(),
                organization.getRemark()
        );
    }

    private String toStringId(Long id) {
        return id == null ? null : id.toString();
    }
}
