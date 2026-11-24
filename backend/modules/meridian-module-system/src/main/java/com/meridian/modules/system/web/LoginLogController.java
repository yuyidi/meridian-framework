package com.meridian.modules.system.web;

import com.meridian.modules.system.dto.LoginLogPageRequest;
import com.meridian.modules.system.dto.LoginLogResponse;
import com.meridian.modules.system.service.SystemLoginLogService;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.RequirePermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class LoginLogController {
    private final SystemLoginLogService loginLogService;

    public LoginLogController(SystemLoginLogService loginLogService) {
        this.loginLogService = loginLogService;
    }

    @GetMapping("/login-logs")
    @RequirePermission("system:login-log:list")
    public Result<PageResult<LoginLogResponse>> page(LoginLogPageRequest request) {
        return Result.success(loginLogService.pageLoginLogs(request));
    }
}
