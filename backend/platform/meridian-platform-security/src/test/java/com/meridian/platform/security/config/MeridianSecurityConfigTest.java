package com.meridian.platform.security.config;

import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.jwt.MeridianJwtConverter;
import com.meridian.platform.security.permission.PermissionProvider;
import com.meridian.platform.security.user.ActiveUserFilter;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MeridianSecurityConfigTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtConverterCreatesCurrentPrincipalWithUserRoleAndJwtDetails() {
        Jwt jwt = jwt("42", "alice");

        MeridianAuthenticationToken authentication = new MeridianJwtConverter().convert(jwt);

        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isEqualTo(new CurrentPrincipal(42L, "alice"));
        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_USER");
        assertThat(authentication.getDetails()).isSameAs(jwt);
    }

    @Test
    void activeUserFilterRefreshesRoleAndPermissionAuthoritiesFromReadModel() throws Exception {
        AuthUserLoader userLoader = mock(AuthUserLoader.class);
        PermissionProvider permissionProvider = mock(PermissionProvider.class);
        when(userLoader.findActiveById(42L)).thenReturn(Optional.of(new AuthUser(
                42L, "alice", "encoded", "Alice", true
        )));
        when(permissionProvider.loadRoleCodes(42L)).thenReturn(Set.of(
                "SUPER_ADMIN",
                "ROLE_SUPER_ADMIN",
                "PRODUCT OWNER"
        ));
        when(permissionProvider.loadPermissions(42L)).thenReturn(Set.of(
                "system:user:list",
                "ROLE_SUPER_ADMIN",
                "system:user"
        ));
        FilterChain filterChain = mock(FilterChain.class);
        authenticate(42L, "alice");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ActiveUserFilter(userLoader, permissionProvider, new SecurityErrorWriter())
                .doFilter(new MockHttpServletRequest(), response, filterChain);

        verify(filterChain).doFilter(any(HttpServletRequest.class), any(HttpServletResponse.class));
        MeridianAuthenticationToken refreshed = currentAuthentication();
        assertThat(refreshed.getPrincipal()).isEqualTo(new CurrentPrincipal(42L, "alice"));
        assertThat(refreshed.getAuthorities())
                .extracting("authority")
                .containsExactlyInAnyOrder("ROLE_SUPER_ADMIN", "PERMISSION_system:user:list");
    }

    @Test
    void activeUserFilterRejectsMissingActiveUserWithUnifiedUnauthorizedJson() throws Exception {
        AuthUserLoader userLoader = mock(AuthUserLoader.class);
        PermissionProvider permissionProvider = mock(PermissionProvider.class);
        when(userLoader.findActiveById(42L)).thenReturn(Optional.empty());
        FilterChain filterChain = mock(FilterChain.class);
        authenticate(42L, "alice");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ActiveUserFilter(userLoader, permissionProvider, new SecurityErrorWriter())
                .doFilter(new MockHttpServletRequest(), response, filterChain);

        verify(filterChain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualToIgnoringWhitespace("""
                {"code":"AUTH_1002","message":"Authentication required","data":null,"traceId":null}
                """);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void activeUserFilterIgnoresOtherAuthenticationTokens() throws Exception {
        AuthUserLoader userLoader = mock(AuthUserLoader.class);
        FilterChain filterChain = mock(FilterChain.class);
        UsernamePasswordAuthenticationToken existing = UsernamePasswordAuthenticationToken.authenticated(
                "alice", "credentials", List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(existing);
        SecurityContextHolder.setContext(context);

        new ActiveUserFilter(userLoader, mock(PermissionProvider.class), new SecurityErrorWriter())
                .doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), filterChain);

        verify(filterChain).doFilter(any(HttpServletRequest.class), any(HttpServletResponse.class));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing);
        verifyNoInteractions(userLoader);
    }

    @Test
    void securityErrorWriterWritesUnifiedForbiddenJson() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new SecurityErrorWriter().writeForbidden(response);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualToIgnoringWhitespace("""
                {"code":"AUTH_1003","message":"Access denied","data":null,"traceId":null}
                """);
    }

    @Test
    void securityBeansUseBcryptAndConfiguredHmacSha256Secret() {
        MeridianSecurityConfig configuration = new MeridianSecurityConfig();
        PasswordEncoder passwordEncoder = configuration.meridianPasswordEncoder();
        JwtProperties properties = new JwtProperties(
                "test-secret-test-secret-test-secret-123456",
                "meridian-framework",
                java.time.Duration.ofSeconds(120),
                java.time.Duration.ofDays(7)
        );
        JwtDecoder decoder = configuration.meridianJwtDecoder(new JwtTokenService(properties));

        assertThat(passwordEncoder.matches("password", passwordEncoder.encode("password"))).isTrue();
        assertThatThrownBy(() -> decoder.decode("not-a-jwt")).isInstanceOf(JwtException.class);
    }

    private Jwt jwt(String subject, String username) {
        Instant issuedAt = Instant.parse("2026-01-01T00:00:00Z");
        Instant expiresAt = issuedAt.plusSeconds(120);
        return new Jwt(
                "token-value",
                issuedAt,
                expiresAt,
                Map.of("alg", "HS256"),
                Map.of("sub", subject, "username", username, "token_use", "access")
        );
    }

    private void authenticate(long userId, String username) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, username),
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
        SecurityContextHolder.setContext(context);
    }

    private MeridianAuthenticationToken currentAuthentication() {
        return (MeridianAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
    }

}
