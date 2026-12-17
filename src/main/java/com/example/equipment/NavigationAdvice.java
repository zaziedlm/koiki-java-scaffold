package com.example.equipment;

import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.koikifw.identity.FrameworkPrincipal;
import org.koikifw.identity.IdentityQuery;
import org.koikifw.identity.IdentityUser;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Supplies the header menu to every page from the signed-in user's permissions. */
@ControllerAdvice
class NavigationAdvice {

    private final IdentityQuery identityQuery;

    NavigationAdvice(IdentityQuery identityQuery) {
        this.identityQuery = identityQuery;
    }

    @ModelAttribute("nav")
    Navigation navigation(@Nullable Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof FrameworkPrincipal principal)) {
            return Navigation.ANONYMOUS;
        }
        Set<String> permissions = principal.permissions();
        String email = identityQuery.findById(principal.userId()).map(IdentityUser::email).orElse("");
        return new Navigation(true, email,
                permissions.contains(Permissions.LENDING_REQUEST),
                permissions.contains(Permissions.LENDING_PROCESS),
                permissions.contains(Permissions.EQUIPMENT_MANAGE),
                permissions.contains(Permissions.MEMBER_ADMIN));
    }

    /** Header state. Flags only hide links; the server still checks every request. */
    record Navigation(boolean signedIn, String email, boolean canRequest, boolean canProcess,
            boolean canManageAssets, boolean canAdminMembers) {
        static final Navigation ANONYMOUS = new Navigation(false, "", false, false, false, false);

        public boolean hasNoRole() {
            return signedIn && !canRequest && !canProcess && !canManageAssets && !canAdminMembers;
        }
    }

    /** Application login page; Spring Security processes the POST. */
    @Controller
    static class LoginController {
        @GetMapping("/login")
        String login() {
            return "login";
        }
    }
}
