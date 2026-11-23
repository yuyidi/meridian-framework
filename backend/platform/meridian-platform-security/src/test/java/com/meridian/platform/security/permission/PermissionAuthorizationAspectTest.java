package com.meridian.platform.security.permission;

import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class PermissionAuthorizationAspectTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allowsRequiredPermission() {
        authenticate("PERMISSION_profile:view:read");

        assertThat(service().profile()).isEqualTo("profile");
    }

    @Test
    void allowsSuperAdminAuthority() {
        authenticate("ROLE_SUPER_ADMIN");

        assertThat(service().profile()).isEqualTo("profile");
    }

    @Test
    void rejectsMissingPermission() {
        authenticate("PERMISSION_another:permission:code");

        Throwable exception = catchThrowable(() -> service().profile());

        assertThat(exception).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) exception).getErrorCode())
                .isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void rejectsLegacyUnprefixedPermissionAuthority() {
        authenticate("profile:view:read");

        Throwable exception = catchThrowable(() -> service().profile());

        assertThat(exception).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) exception).getErrorCode())
                .isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void rejectsMalformedRequiredPermission() {
        authenticate("PERMISSION_system:user");

        Throwable exception = catchThrowable(() -> service().invalidPermission());

        assertThat(exception).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) exception).getErrorCode())
                .isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void superAdminDoesNotBypassMalformedRequiredPermission() {
        authenticate("ROLE_SUPER_ADMIN");

        Throwable exception = catchThrowable(() -> service().invalidPermission());

        assertThat(exception).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) exception).getErrorCode())
                .isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void rejectsUnauthenticatedRequest() {
        Throwable exception = catchThrowable(() -> service().profile());

        assertThat(exception).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) exception).getErrorCode())
                .isEqualTo(StandardErrorCode.AUTH_UNAUTHORIZED);
    }

    @Test
    void rejectsAuthenticationThatIsNotAMeridianToken() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "admin", "credentials", List.of(new SimpleGrantedAuthority("PERMISSION_profile:view:read"))
        ));
        SecurityContextHolder.setContext(context);

        Throwable exception = catchThrowable(() -> service().profile());

        assertThat(exception).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) exception).getErrorCode())
                .isEqualTo(StandardErrorCode.AUTH_UNAUTHORIZED);
    }

    private void authenticate(String authority) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(1L, "admin"),
                List.of(new SimpleGrantedAuthority(authority))
        ));
        SecurityContextHolder.setContext(context);
    }

    private SecuredService service() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new SecuredService());
        factory.addAspect(new PermissionAuthorizationAspect());
        return factory.getProxy();
    }

    public static class SecuredService {
        @RequirePermission("profile:view:read")
        public String profile() {
            return "profile";
        }

        @RequirePermission("system:user")
        public String invalidPermission() {
            return "invalid";
        }
    }
}
