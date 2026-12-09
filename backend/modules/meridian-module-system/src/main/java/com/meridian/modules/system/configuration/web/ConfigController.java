package com.meridian.modules.system.configuration.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.configuration.dto.ConfigResponse;
import com.meridian.modules.system.configuration.dto.ConfigUpdateRequest;
import com.meridian.modules.system.configuration.service.SystemConfigService;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class ConfigController {
    private final SystemConfigService configService;

    public ConfigController(SystemConfigService configService) {
        this.configService = configService;
    }

    @GetMapping("/configs")
    @PreAuthorize("hasAuthority('PERMISSION_system:config:list')")
    public Result<List<ConfigResponse>> list() {
        return Result.success(configService.listConfigs());
    }

    @OperationLog(module = "系统配置", action = "更新配置")
    @PutMapping("/configs")
    @PreAuthorize("hasAuthority('PERMISSION_system:config:update')")
    public Result<Void> update(@Valid @RequestBody ConfigUpdateRequest request) {
        configService.updateConfigs(request);
        return Result.success();
    }
}
