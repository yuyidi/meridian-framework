package com.meridian.modules.system.operationlog.web;

import com.meridian.modules.system.operationlog.dto.OperationLogPageRequest;
import com.meridian.modules.system.operationlog.dto.OperationLogResponse;
import com.meridian.modules.system.operationlog.service.SystemOperationLogService;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class OperationLogController {
    private final SystemOperationLogService operationLogService;

    public OperationLogController(SystemOperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @GetMapping("/operation-logs")
    @PreAuthorize("hasAuthority('PERMISSION_system:operation-log:list')")
    public Result<PageResult<OperationLogResponse>> page(OperationLogPageRequest request) {
        return Result.success(operationLogService.pageOperationLogs(request));
    }
}
