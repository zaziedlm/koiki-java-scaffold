package com.example.equipment;

import java.util.List;

/**
 * Permission and role codes of the application, stored in the Framework Identity.
 *
 * <p>The role catalog is created once by the local bootstrap ({@link LocalAdminProvisioner}).
 * Use Cases repeat the permission literals in {@code @PreAuthorize}.
 */
public final class Permissions {

    /** User registration, role assignment and account status. */
    public static final String MEMBER_ADMIN = "MEMBER:ADMIN";
    /** Equipment ledger maintenance. */
    public static final String EQUIPMENT_MANAGE = "EQUIPMENT:MANAGE";
    /** Approve, reject, lend, return and cancel any reservation. */
    public static final String LENDING_PROCESS = "LENDING:PROCESS";
    /** Search equipment and manage one's own reservations. */
    public static final String LENDING_REQUEST = "LENDING:REQUEST";

    public static final String ROLE_ADMIN = "APP_ADMIN";
    public static final String ROLE_STAFF = "EQUIPMENT_STAFF";
    public static final String ROLE_USER = "EQUIPMENT_USER";

    /** Role catalog in display order: code, Japanese label, granted permissions. */
    public static final List<RoleDefinition> ROLES = List.of(
            new RoleDefinition(ROLE_ADMIN, "管理者", List.of(MEMBER_ADMIN)),
            new RoleDefinition(ROLE_STAFF, "備品担当", List.of(EQUIPMENT_MANAGE, LENDING_PROCESS)),
            new RoleDefinition(ROLE_USER, "利用者", List.of(LENDING_REQUEST)));

    private Permissions() {
    }

    /** One role of the catalog. */
    public record RoleDefinition(String code, String label, List<String> permissions) {
        public RoleDefinition {
            permissions = List.copyOf(permissions);
        }
    }
}
