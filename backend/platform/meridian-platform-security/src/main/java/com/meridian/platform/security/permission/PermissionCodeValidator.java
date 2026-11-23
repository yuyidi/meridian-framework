package com.meridian.platform.security.permission;

import java.util.regex.Pattern;

/** Validates Meridian permission codes before they enter the authority namespace. */
public final class PermissionCodeValidator {
    private static final Pattern PERMISSION_CODE_PATTERN =
            Pattern.compile("^[a-z][a-z0-9-]*(:[a-z][a-z0-9-]*){2}$");

    private PermissionCodeValidator() {
    }

    public static boolean isValid(String permissionCode) {
        return permissionCode != null
                && PERMISSION_CODE_PATTERN.matcher(permissionCode).matches();
    }
}
