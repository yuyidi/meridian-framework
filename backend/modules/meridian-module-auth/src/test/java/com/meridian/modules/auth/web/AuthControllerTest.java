package com.meridian.modules.auth.web;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.service.LoginService;
import com.meridian.modules.auth.service.LogoutService;
import com.meridian.modules.auth.service.RefreshFlowService;
import com.meridian.modules.system.shared.model.UserSummary;
import com.meridian.platform.core.result.Result;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerTest {

    private final LoginService loginService = Mockito.mock(LoginService.class);
    private final RefreshFlowService refreshFlowService = Mockito.mock(RefreshFlowService.class);
    private final LogoutService logoutService = Mockito.mock(LogoutService.class);
    private final AuthController controller =
            new AuthController(loginService, refreshFlowService, logoutService);

    @Test
    void controllerExposesRequiredEndpointMethodsAndDelegatesToAuthenticationServices() {
        when(loginService.login(any(LoginRequest.class), any(), any())).thenReturn(new LoginResponse(
                "access", 7200, new UserSummary("1", "admin", "Administrator", Set.of("SUPER_ADMIN"))
        ));

        Result<LoginResponse> login = controller.login(
                new LoginRequest("admin", "password"),
                new MockHttpServletRequest(),
                new MockHttpServletResponse()
        );

        assertThat(login).isNotNull();
        assertThat(login.getCode()).isEqualTo(0);
        assertThat(login.getData()).isNotNull();
        verify(loginService).login(eq(new LoginRequest("admin", "password")), any(), any());

        controller.refresh(new MockHttpServletRequest(), new MockHttpServletResponse());
        verify(refreshFlowService).refresh(any(), any());

        controller.logout(new MockHttpServletRequest(), new MockHttpServletResponse());
        verify(logoutService).logout(any(), any());
    }
}
