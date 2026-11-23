package com.meridian.platform.security.user;

import com.meridian.platform.security.config.SecurityErrorWriter;
import com.meridian.platform.security.permission.PermissionCodeValidator;
import com.meridian.platform.security.permission.PermissionProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Refreshes the active user and authorization authorities on every authenticated request. */
public class ActiveUserFilter extends OncePerRequestFilter {
    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");

    private final AuthUserLoader userLoader;
    private final PermissionProvider permissionProvider;
    private final SecurityErrorWriter errorWriter;

    public ActiveUserFilter(
            AuthUserLoader userLoader,
            PermissionProvider permissionProvider,
            SecurityErrorWriter errorWriter
    ) {
        this.userLoader = userLoader;
        this.permissionProvider = permissionProvider;
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken meridianToken)) {
            filterChain.doFilter(request, response);
            return;
        }

        CurrentPrincipal principal = meridianToken.getPrincipal();
        Optional<AuthUser> activeUser = userLoader.findActiveById(principal.userId());
        if (activeUser.isEmpty()) {
            SecurityContextHolder.clearContext();
            errorWriter.writeUnauthorized(response);
            return;
        }

        Collection<? extends GrantedAuthority> authorities = refreshedAuthorities(
                permissionProvider.loadRoleCodes(principal.userId()),
                permissionProvider.loadPermissions(principal.userId())
        );
        MeridianAuthenticationToken refreshedToken = new MeridianAuthenticationToken(
                new CurrentPrincipal(activeUser.get().id(), activeUser.get().username()),
                authorities
        );
        refreshedToken.setDetails(meridianToken.getDetails());

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(refreshedToken);
        SecurityContextHolder.setContext(context);
        filterChain.doFilter(request, response);
    }

    private Collection<GrantedAuthority> refreshedAuthorities(
            Set<String> roleCodes,
            Set<String> permissions
    ) {
        Set<String> authorityNames = new LinkedHashSet<>();
        Optional.ofNullable(roleCodes).stream()
                .flatMap(Collection::stream)
                .filter(this::isValidRoleCode)
                .map(roleCode -> "ROLE_" + roleCode)
                .forEach(authorityNames::add);
        Optional.ofNullable(permissions).stream()
                .flatMap(Collection::stream)
                .filter(this::isValidPermissionCode)
                .map(permission -> "PERMISSION_" + permission)
                .forEach(authorityNames::add);
        return authorityNames.stream()
                .map(SimpleGrantedAuthority::new)
                .map(authority -> (GrantedAuthority) authority)
                .toList();
    }

    private boolean isValidRoleCode(String roleCode) {
        return roleCode != null
                && !roleCode.startsWith("ROLE_")
                && ROLE_CODE_PATTERN.matcher(roleCode).matches();
    }

    private boolean isValidPermissionCode(String permissionCode) {
        return PermissionCodeValidator.isValid(permissionCode);
    }
}
