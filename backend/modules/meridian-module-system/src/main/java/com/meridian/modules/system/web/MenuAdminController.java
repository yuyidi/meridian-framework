package com.meridian.modules.system.web;

import com.meridian.modules.system.model.MenuNode;
import com.meridian.modules.system.service.SystemRoleService;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.RequirePermission;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class MenuAdminController {
    private final SystemRoleService roleService;

    public MenuAdminController(SystemRoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping("/menus")
    @RequirePermission("system:menu:list")
    public Result<List<MenuNode>> listAdministrationMenus() {
        return Result.success(roleService.listAdministrationMenus());
    }
}
