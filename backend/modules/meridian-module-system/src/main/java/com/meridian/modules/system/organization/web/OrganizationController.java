package com.meridian.modules.system.organization.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.organization.dto.OrgCreateRequest;
import com.meridian.modules.system.organization.dto.OrgDetailResponse;
import com.meridian.modules.system.organization.dto.OrgTreeResponse;
import com.meridian.modules.system.organization.dto.OrgUpdateRequest;
import com.meridian.modules.system.organization.service.SystemOrganizationService;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class OrganizationController {
    private final SystemOrganizationService organizationService;

    public OrganizationController(SystemOrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping("/orgs")
    @PreAuthorize("hasAuthority('PERMISSION_system:org:list')")
    public Result<List<OrgTreeResponse>> list() {
        return Result.success(organizationService.listTree());
    }

    @OperationLog(module = "组织管理", action = "创建组织")
    @PostMapping("/orgs")
    @PreAuthorize("hasAuthority('PERMISSION_system:org:create')")
    public Result<OrgDetailResponse> create(@Valid @RequestBody OrgCreateRequest request) {
        return Result.success(organizationService.create(request));
    }

    @OperationLog(module = "组织管理", action = "更新组织")
    @PutMapping("/orgs/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:org:update')")
    public Result<OrgDetailResponse> update(@PathVariable Long id, @Valid @RequestBody OrgUpdateRequest request) {
        return Result.success(organizationService.update(id, request));
    }

    @OperationLog(module = "组织管理", action = "删除组织")
    @DeleteMapping("/orgs/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:org:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        organizationService.delete(id);
        return Result.success();
    }
}
