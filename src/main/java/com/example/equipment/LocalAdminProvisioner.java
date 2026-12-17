package com.example.equipment;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.koikifw.audit.AuditActor;
import org.koikifw.audit.AuditEvent;
import org.koikifw.audit.AuditResult;
import org.koikifw.audit.BusinessAuditRecorder;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Local, first-user provisioning pinned to the preview.2 Identity schema; never a Web API.
 *
 * <p>Creates, in one transaction and only for an empty Identity: the application role catalog
 * ({@link Permissions#ROLES}), the first administrator with {@link Permissions#ROLE_ADMIN}, and
 * the administrator's member profile. The public {@code IdentityAdministration} needs an
 * authenticated actor and offers no role version lookup, so neither step can use it here.
 */
final class LocalAdminProvisioner {

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transaction;
    private final BusinessAuditRecorder audit;
    private final Clock clock;

    LocalAdminProvisioner(JdbcClient jdbc, PasswordEncoder encoder,
            PlatformTransactionManager manager, BusinessAuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.transaction = new TransactionTemplate(manager);
        this.audit = audit;
        this.clock = clock;
    }

    void create(String email, String displayName, char[] password) {
        String address = email.trim();
        if (address.isEmpty() || address.length() > 320 || !address.contains("@")
                || address.codePoints().anyMatch(c -> c > 127 || Character.isWhitespace(c)
                        || Character.isISOControl(c))) {
            throw new IllegalArgumentException("Enter a valid ASCII email address.");
        }
        String name = Normalizer.normalize(displayName.strip(), Normalizer.Form.NFC);
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 100
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Use a display name of 1 to 100 characters.");
        }
        String normalized = Normalizer.normalize(new String(password), Normalizer.Form.NFC);
        int length = normalized.codePointCount(0, normalized.length());
        if (length < 15 || length > 128) {
            throw new IllegalArgumentException("Use a password of 15 to 128 characters.");
        }
        // The Framework default is bcrypt: reject inputs it would truncate or refuse.
        if (normalized.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("The password must fit within 72 UTF-8 bytes.");
        }
        String encoded = encoder.encode(normalized);
        transaction.executeWithoutResult(status -> {
            // Serializes concurrent first-user attempts. Existing accounts are never overwritten.
            jdbc.sql("lock table koiki_user in exclusive mode").update();
            if (jdbc.sql("select count(*) from koiki_user").query(Long.class).single() != 0) {
                throw new IllegalStateException("Identity already has users; initial registration refused.");
            }
            if (jdbc.sql("select count(*) from koiki_role").query(Long.class).single() != 0
                    || jdbc.sql("select count(*) from koiki_permission").query(Long.class).single() != 0) {
                throw new IllegalStateException("Identity already has roles; initial registration refused.");
            }
            Map<String, UUID> roles = createRoleCatalog();
            UUID user = UUID.randomUUID();
            jdbc.sql("""
                    insert into koiki_user(user_id, email, canonical_email, status, version)
                    values (:id, :email, :canonical, 'ACTIVE', 0)
                    """).param("id", user).param("email", address)
                    .param("canonical", address.toLowerCase(Locale.ROOT)).update();
            jdbc.sql("insert into koiki_password_credential(user_id, encoded_password) values (:id, :password)")
                    .param("id", user).param("password", encoded).update();
            jdbc.sql("insert into koiki_user_role(user_id, role_id) values (:user, :role)")
                    .param("user", user).param("role", roles.get(Permissions.ROLE_ADMIN)).update();
            OffsetDateTime now = OffsetDateTime.now(clock);
            jdbc.sql("""
                    insert into member_profile(user_id, email, display_name, created_at, updated_at, version)
                    values (:id, :email, :name, :now, :now, 0)
                    """).param("id", user).param("email", address).param("name", name).param("now", now)
                    .update();
            // No authenticated actor exists yet. Do not fabricate a FrameworkPrincipal.
            audit.record(AuditEvent.of("EQUIPMENT_BOOTSTRAP", AuditActor.anonymous(),
                    "CREATE_INITIAL_ADMIN", AuditResult.SUCCESS).withSubject(user.toString()));
        });
    }

    private Map<String, UUID> createRoleCatalog() {
        Map<String, UUID> permissions = new HashMap<>();
        Map<String, UUID> roles = new HashMap<>();
        for (Permissions.RoleDefinition role : Permissions.ROLES) {
            UUID roleId = UUID.randomUUID();
            jdbc.sql("insert into koiki_role(role_id, role_code) values (:id, :code)")
                    .param("id", roleId).param("code", role.code()).update();
            roles.put(role.code(), roleId);
            for (String permission : role.permissions()) {
                UUID permissionId = permissions.computeIfAbsent(permission, code -> {
                    UUID id = UUID.randomUUID();
                    jdbc.sql("insert into koiki_permission(permission_id, permission_code) values (:id, :code)")
                            .param("id", id).param("code", code).update();
                    return id;
                });
                jdbc.sql("insert into koiki_role_permission(role_id, permission_id) values (:role, :permission)")
                        .param("role", roleId).param("permission", permissionId).update();
            }
        }
        return roles;
    }
}
