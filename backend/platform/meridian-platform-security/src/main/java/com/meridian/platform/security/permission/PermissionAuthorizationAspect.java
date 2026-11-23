package com.meridian.platform.security.permission;

import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Aspect
public class PermissionAuthorizationAspect {

    @Around("@annotation(permission)")
    public Object enforcePermission(ProceedingJoinPoint joinPoint, RequirePermission permission) throws Throwable {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken) || !authentication.isAuthenticated()) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_UNAUTHORIZED,
                    "Authentication required",
                    401
            );
        }

        boolean allowed = authentication.getAuthorities().stream()
                .anyMatch(authority -> permission.value().equals(authority.getAuthority())
                        || "ROLE_SUPER_ADMIN".equals(authority.getAuthority()));
        if (!allowed) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_FORBIDDEN,
                    "Permission denied",
                    403
            );
        }

        return joinPoint.proceed();
    }
}
