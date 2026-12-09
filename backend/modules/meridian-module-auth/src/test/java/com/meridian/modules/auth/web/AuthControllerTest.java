package com.meridian.modules.auth.web;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.service.AuthService;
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

    private final AuthService authService = Mockito.mock(AuthService.class);
    private final AuthController controller = new AuthController(authService);

    @Test
    void controllerExposesRequiredEndpointMethodsAndDelegatesToAuthService() {
        when(authService.login(any(LoginRequest.class), any(), any())).thenReturn(new LoginResponse(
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
        verify(authService).login(eq(new LoginRequest("admin", "password")), any(), any());

        controller.refresh(new MockHttpServletRequest(), new MockHttpServletResponse());
        verify(authService).refresh(any(), any());

        controller.logout(new MockHttpServletRequest(), new MockHttpServletResponse());
        verify(authService).logout(any(), any());
    }
}
