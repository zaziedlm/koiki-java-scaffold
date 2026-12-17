package com.example.equipment.lending.domain.model;

import java.util.Objects;

/** A lending business rule refused the operation; the reservation is left unchanged. */
public final class ReservationRuleViolation extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** The rule that refused the operation. */
    public enum Rule {
        PERIOD_REVERSED,
        START_IN_PAST,
        START_TOO_FAR_AHEAD,
        PERIOD_TOO_LONG,
        PURPOSE_INVALID,
        REASON_REQUIRED,
        COMMENT_TOO_LONG,
        INVALID_STATE,
        SELF_DECISION,
        NOT_REQUESTER,
        OUTSIDE_LENDING_PERIOD,
        ASSET_UNAVAILABLE,
        PERIOD_CONFLICT,
        ASSET_ALREADY_LENT
    }

    private final Rule rule;

    public ReservationRuleViolation(Rule rule) {
        super("Lending rule violated: " + rule);
        this.rule = Objects.requireNonNull(rule, "rule");
    }

    public Rule rule() {
        return rule;
    }
}
