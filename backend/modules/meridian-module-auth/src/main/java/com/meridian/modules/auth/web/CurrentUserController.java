package com.meridian.modules.auth.web;

import com.meridian.modules.auth.dto.ProfileResponse;
import com.meridian.modules.system.model.MenuNode;
import com.meridian.modules.system.service.SystemMenuService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.PermissionProvider;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
public class CurrentUserController {
    private final AuthUserLoader userLoader;
    private final SystemMenuService menuService;
    private final PermissionProvider permissionProvider;

    public CurrentUserController(
            AuthUserLoader userLoader,
            SystemMenuService menuService,
            PermissionProvider permissionProvider
    ) {
        this.userLoader = userLoader;
        this.menuService = menuService;
        this.permissionProvider = permissionProvider;
    }

    @GetMapping("/profile")
    public Result<ProfileResponse> profile() {
        Long userId = currentUserId();
        AuthUser user = userLoader.findActiveById(userId)
                .orElseThrow(this::authenticationRequired);
        return Result.success(new ProfileResponse(
                String.valueOf(user.id()),
                user.username(),
                user.nickname(),
                new TreeSet<>(permissionProvider.loadRoleCodes(userId))
        ));
    }

    @GetMapping("/menus")
    public Result<List<MenuNode>> menus() {
        return Result.success(menuService.loadMenuTree(currentUserId()));
    }

    @GetMapping("/permissions")
    public Result<List<String>> permissions() {
        return Result.success(permissionProvider.loadPermissions(currentUserId()).stream()
                .sorted(Comparator.naturalOrder())
                .toList());
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken token) || !authentication.isAuthenticated()) {
            throw authenticationRequired();
        }
        return token.getPrincipal().userId();
    }

    private BusinessException authenticationRequired() {
        return new BusinessException(
                StandardErrorCode.AUTH_UNAUTHORIZED,
                "Authentication required",
                401
        );
    }
}
