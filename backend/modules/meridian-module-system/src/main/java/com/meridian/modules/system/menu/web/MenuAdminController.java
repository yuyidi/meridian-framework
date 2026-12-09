package com.meridian.modules.system.menu.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.menu.dto.MenuCreateRequest;
import com.meridian.modules.system.menu.dto.MenuDetailResponse;
import com.meridian.modules.system.menu.dto.MenuUpdateRequest;
import com.meridian.modules.system.menu.service.SystemMenuAdminService;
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
public class MenuAdminController {
    private final SystemMenuAdminService menuService;

    public MenuAdminController(SystemMenuAdminService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/menus")
    @PreAuthorize("hasAuthority('PERMISSION_system:menu:list')")
    public Result<List<MenuDetailResponse>> listAdministrationMenus() {
        return Result.success(menuService.listManagementTree());
    }

    @OperationLog(module = "菜单管理", action = "创建菜单")
    @PostMapping("/menus")
    @PreAuthorize("hasAuthority('PERMISSION_system:menu:create')")
    public Result<MenuDetailResponse> create(@Valid @RequestBody MenuCreateRequest request) {
        return Result.success(menuService.create(request));
    }

    @OperationLog(module = "菜单管理", action = "更新菜单")
    @PutMapping("/menus/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:menu:update')")
    public Result<MenuDetailResponse> update(@PathVariable Long id, @Valid @RequestBody MenuUpdateRequest request) {
        return Result.success(menuService.update(id, request));
    }

    @OperationLog(module = "菜单管理", action = "删除菜单")
    @DeleteMapping("/menus/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:menu:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        menuService.delete(id);
        return Result.success();
    }
}
