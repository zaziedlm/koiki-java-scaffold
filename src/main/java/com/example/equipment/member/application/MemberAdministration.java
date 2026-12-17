package com.example.equipment.member.application;

import com.example.equipment.CurrentUser;
import com.example.equipment.Permissions;
import com.example.equipment.member.adapter.outbound.persistence.MemberProfileEntity;
import com.example.equipment.member.adapter.outbound.persistence.MemberProfileRepository;
import com.example.equipment.member.application.MemberViews.MemberDetail;
import com.example.equipment.member.application.MemberViews.MemberSummary;
import com.example.equipment.member.application.MemberViews.NewMember;
import com.example.equipment.member.application.MemberViews.RoleOption;
import java.text.Normalizer;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.koikifw.audit.AuditActor;
import org.koikifw.audit.AuditEvent;
import org.koikifw.audit.AuditResult;
import org.koikifw.audit.BusinessAuditRecorder;
import org.koikifw.identity.FrameworkUserId;
import org.koikifw.identity.IdentityAdministration;
import org.koikifw.identity.IdentityOperationException;
import org.koikifw.identity.IdentityQuery;
import org.koikifw.identity.IdentityUser;
import org.koikifw.identity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 利用者管理 Use Cases. Identity state (account, password, roles, status) changes only through
 * the Framework {@link IdentityAdministration}, which also writes its own audit records.
 */
@Service
@Transactional
@PreAuthorize("hasAuthority('MEMBER:ADMIN')")
public class MemberAdministration {

    static final int PAGE_SIZE = 20;

    private final IdentityAdministration identity;
    private final IdentityQuery identityQuery;
    private final MemberProfileRepository profiles;
    private final BusinessAuditRecorder audit;
    private final Clock clock;

    public MemberAdministration(IdentityAdministration identity, IdentityQuery identityQuery,
            MemberProfileRepository profiles, BusinessAuditRecorder audit, Clock clock) {
        this.identity = identity;
        this.identityQuery = identityQuery;
        this.profiles = profiles;
        this.audit = audit;
        this.clock = clock;
    }

    /** Assignable roles in display order. */
    @Transactional(readOnly = true)
    public List<RoleOption> roles() {
        return Permissions.ROLES.stream()
                .map(role -> new RoleOption(role.code(), role.label(), role.permissions()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<MemberSummary> search(String keyword, int page) {
        return profiles.search(keyword.strip(), PageRequest.of(Math.max(page, 0), PAGE_SIZE))
                .map(profile -> {
                    Optional<IdentityUser> user = identityQuery.findById(idOf(profile.userId()));
                    return new MemberSummary(profile.userId(), profile.email(), profile.displayName(),
                            user.map(found -> found.status().name()).orElse("UNKNOWN"),
                            user.map(found -> roleLabels(found.roleCodes())).orElse(List.of()));
                });
    }

    @Transactional(readOnly = true)
    public MemberDetail find(UUID userId) {
        MemberProfileEntity profile = profiles.findById(userId)
                .orElseThrow(() -> new MemberOperationException(MemberFailure.NOT_FOUND));
        IdentityUser user = requireIdentity(userId);
        return new MemberDetail(userId, user.email(), profile.displayName(), user.status().name(),
                user.roleCodes(), roleLabels(user.roleCodes()), user.version(), profile.version(),
                profile.createdAt(), userId.equals(CurrentUser.id()));
    }

    /** Creates the account, its password and roles, and the profile in one transaction. */
    public UUID register(NewMember input) {
        String displayName = validDisplayName(input.displayName());
        requireKnownRoles(input.roleCodes());
        try {
            FrameworkUserId id = identity.createUser(input.email().strip());
            identity.setLocalPassword(id, input.password(), requireIdentity(id.value()).version());
            for (String role : orderedRoles(input.roleCodes())) {
                identity.assignRole(id, role, requireIdentity(id.value()).version());
            }
            IdentityUser created = requireIdentity(id.value());
            profiles.save(new MemberProfileEntity(id.value(), created.email(), displayName, clock.instant()));
            record("REGISTER", id.value());
            return id.value();
        } catch (IdentityOperationException exception) {
            throw MemberOperationException.from(exception);
        }
    }

    public void rename(UUID userId, String displayName, long expectedProfileVersion) {
        String name = validDisplayName(displayName);
        MemberProfileEntity profile = profiles.findById(userId)
                .orElseThrow(() -> new MemberOperationException(MemberFailure.NOT_FOUND));
        if (profile.version() != expectedProfileVersion) {
            throw new MemberOperationException(MemberFailure.CONCURRENT_MODIFICATION);
        }
        profile.rename(name, clock.instant());
        record("RENAME", userId);
    }

    /**
     * Makes the user's application roles exactly {@code roleCodes}. Roles outside the catalog are
     * left untouched. The Framework invalidates the user's sessions on every change.
     */
    public void changeRoles(UUID userId, Set<String> roleCodes, long expectedIdentityVersion) {
        requireKnownRoles(roleCodes);
        IdentityUser user = requireVersion(userId, expectedIdentityVersion);
        if (isSelf(userId) && !roleCodes.contains(Permissions.ROLE_ADMIN)) {
            throw new MemberOperationException(MemberFailure.SELF_LOCKOUT);
        }
        FrameworkUserId id = idOf(userId);
        try {
            for (Permissions.RoleDefinition role : Permissions.ROLES) {
                boolean wanted = roleCodes.contains(role.code());
                boolean held = user.roleCodes().contains(role.code());
                if (wanted && !held) {
                    identity.assignRole(id, role.code(), requireIdentity(userId).version());
                } else if (!wanted && held) {
                    identity.revokeRole(id, role.code(), requireIdentity(userId).version());
                }
            }
        } catch (IdentityOperationException exception) {
            throw MemberOperationException.from(exception);
        }
    }

    public void changeStatus(UUID userId, boolean active, long expectedIdentityVersion) {
        IdentityUser user = requireVersion(userId, expectedIdentityVersion);
        if (!active && isSelf(userId)) {
            throw new MemberOperationException(MemberFailure.SELF_LOCKOUT);
        }
        if ((user.status() == UserStatus.ACTIVE) == active) {
            return;
        }
        try {
            if (active) {
                identity.enable(idOf(userId), expectedIdentityVersion);
            } else {
                identity.disable(idOf(userId), expectedIdentityVersion);
            }
        } catch (IdentityOperationException exception) {
            throw MemberOperationException.from(exception);
        }
    }

    /** Sets a new password and clears a login lock. The caller clears {@code password}. */
    public void resetPassword(UUID userId, char[] password, long expectedIdentityVersion) {
        requireVersion(userId, expectedIdentityVersion);
        try {
            identity.setLocalPassword(idOf(userId), password, expectedIdentityVersion);
            identity.unlockLocalCredential(idOf(userId));
        } catch (IdentityOperationException exception) {
            throw MemberOperationException.from(exception);
        }
    }

    private IdentityUser requireVersion(UUID userId, long expectedVersion) {
        IdentityUser user = requireIdentity(userId);
        if (user.version() != expectedVersion) {
            throw new MemberOperationException(MemberFailure.CONCURRENT_MODIFICATION);
        }
        return user;
    }

    private IdentityUser requireIdentity(UUID userId) {
        return identityQuery.findById(idOf(userId))
                .orElseThrow(() -> new MemberOperationException(MemberFailure.NOT_FOUND));
    }

    private void record(String action, UUID subject) {
        audit.record(AuditEvent.of("MEMBER", AuditActor.user(CurrentUser.id().toString()), action,
                AuditResult.SUCCESS).withSubject(subject.toString()));
    }

    private static boolean isSelf(UUID userId) {
        return userId.equals(CurrentUser.id());
    }

    private static FrameworkUserId idOf(UUID userId) {
        return FrameworkUserId.parse(userId.toString());
    }

    private static String validDisplayName(String displayName) {
        String name = Normalizer.normalize(displayName.strip(), Normalizer.Form.NFC);
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 100
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new MemberOperationException(MemberFailure.INVALID_INPUT);
        }
        return name;
    }

    private static void requireKnownRoles(Set<String> roleCodes) {
        boolean unknown = roleCodes.stream().anyMatch(code -> Permissions.ROLES.stream()
                .noneMatch(role -> role.code().equals(code)));
        if (unknown) {
            throw new MemberOperationException(MemberFailure.INVALID_INPUT);
        }
    }

    private static List<String> orderedRoles(Set<String> roleCodes) {
        return Permissions.ROLES.stream().map(Permissions.RoleDefinition::code)
                .filter(roleCodes::contains).toList();
    }

    private static List<String> roleLabels(Set<String> roleCodes) {
        return Permissions.ROLES.stream().filter(role -> roleCodes.contains(role.code()))
                .map(Permissions.RoleDefinition::label).toList();
    }
}
