package com.meridian.modules.auth.web;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.dto.RefreshResponse;
import com.meridian.modules.auth.service.LoginService;
import com.meridian.modules.auth.service.LogoutService;
import com.meridian.modules.auth.service.RefreshFlowService;
import com.meridian.platform.core.result.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final LoginService loginService;
    private final RefreshFlowService refreshFlowService;
    private final LogoutService logoutService;

    public AuthController(
            LoginService loginService,
            RefreshFlowService refreshFlowService,
            LogoutService logoutService
    ) {
        this.loginService = loginService;
        this.refreshFlowService = refreshFlowService;
        this.logoutService = logoutService;
    }

    @PostMapping("/auth/login")
    public Result<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        return Result.success(loginService.login(request, httpRequest, httpResponse));
    }

    @PostMapping("/auth/refresh")
    public Result<RefreshResponse> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        return Result.success(refreshFlowService.refresh(httpRequest, httpResponse));
    }

    @PostMapping("/auth/logout")
    public Result<Void> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        logoutService.logout(httpRequest, httpResponse);
        return Result.success();
    }
}
