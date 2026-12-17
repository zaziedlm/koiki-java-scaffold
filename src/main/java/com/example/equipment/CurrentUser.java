package com.example.equipment;

import java.util.UUID;
import org.koikifw.identity.FrameworkPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Reads the signed-in Framework principal for Use Cases; never trusts a caller-supplied ID. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** Returns the authenticated principal, or fails closed. */
    public static FrameworkPrincipal principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || !(authentication.getPrincipal() instanceof FrameworkPrincipal principal)) {
            throw new AccessDeniedException("An authenticated user is required.");
        }
        return principal;
    }

    /** Returns the immutable user ID of the authenticated principal. */
    public static UUID id() {
        return principal().userId().value();
    }

    /** Returns whether the authenticated principal holds the permission. */
    public static boolean has(String permission) {
        return principal().permissions().contains(permission);
    }
}
