package com.meridian.server.rbac;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

public record RbacEndpointContract(
        String httpMethod,
        String path,
        String handler,
        RbacEndpointCategory category,
        String permission
) {
    private static final Set<String> PUBLIC_ENDPOINTS = Set.of(
            "POST /api/auth/login",
            "POST /api/auth/refresh",
            "POST /api/auth/logout"
    );

    private static final Set<String> PERSONAL_ENDPOINTS = Set.of(
            "GET /api/me/menus",
            "GET /api/me/permissions"
    );

    public static List<RbacEndpointContract> from(RequestMappingHandlerMapping mapping) {
        return mapping.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getValue().getBeanType().getPackageName().startsWith("com.meridian.modules"))
                .flatMap(entry -> flatten(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(RbacEndpointContract::path)
                        .thenComparing(RbacEndpointContract::httpMethod))
                .toList();
    }

    private static java.util.stream.Stream<RbacEndpointContract> flatten(
            RequestMappingInfo info,
            HandlerMethod handler
    ) {
        PreAuthorize preAuthorize = handler.getMethodAnnotation(PreAuthorize.class);
        return info.getPatternValues().stream()
                .flatMap(path -> info.getMethodsCondition().getMethods().stream()
                        .map(method -> new RbacEndpointContract(
                                method.name(),
                                path,
                                handler.getBeanType().getSimpleName() + "#" + handler.getMethod().getName(),
                                category(method, path),
                                permission(preAuthorize)
                        )));
    }

    private static RbacEndpointCategory category(RequestMethod method, String path) {
        if (PUBLIC_ENDPOINTS.contains(method.name() + " " + path)) {
            return RbacEndpointCategory.PUBLIC;
        }
        if (PERSONAL_ENDPOINTS.contains(method.name() + " " + path)) {
            return RbacEndpointCategory.PERSONAL;
        }
        return RbacEndpointCategory.RBAC_PROTECTED;
    }

    private static String permission(PreAuthorize preAuthorize) {
        if (preAuthorize == null) {
            return null;
        }
        String value = preAuthorize.value();
        if (!value.startsWith("hasAuthority('PERMISSION_") || !value.endsWith("')")) {
            return null;
        }
        return value.substring("hasAuthority('PERMISSION_".length(), value.length() - 2);
    }
}
