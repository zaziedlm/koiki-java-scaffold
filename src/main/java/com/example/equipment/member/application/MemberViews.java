package com.example.equipment.member.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Read models and inputs of the member Use Cases. */
public final class MemberViews {

    private MemberViews() {
    }

    /** One row of the member list. {@code status} is ACTIVE, DISABLED or UNKNOWN. */
    public record MemberSummary(UUID userId, String email, String displayName, String status,
            List<String> roleLabels) {
        public MemberSummary {
            roleLabels = List.copyOf(roleLabels);
        }
    }

    /** One member with the versions needed for optimistic updates. */
    public record MemberDetail(UUID userId, String email, String displayName, String status,
            Set<String> roleCodes, List<String> roleLabels, long identityVersion, long profileVersion,
            Instant registeredAt, boolean self) {
        public MemberDetail {
            roleCodes = Set.copyOf(roleCodes);
            roleLabels = List.copyOf(roleLabels);
        }
    }

    /** One assignable role. */
    public record RoleOption(String code, String label, List<String> permissions) {
        public RoleOption {
            permissions = List.copyOf(permissions);
        }
    }

    /** Registration input. The caller clears {@code password} after the call. */
    public record NewMember(String email, String displayName, char[] password, Set<String> roleCodes) {
        public NewMember {
            roleCodes = Set.copyOf(roleCodes);
        }
    }
}
