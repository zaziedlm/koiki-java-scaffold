package com.example.equipment.lending.application;

import com.example.equipment.lending.domain.model.ReservationRuleViolation;
import java.util.Objects;

/** Lending Use Case failure. Domain rule violations are translated here for the screens. */
public final class LendingOperationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final LendingFailure failure;

    public LendingOperationException(LendingFailure failure) {
        super("Lending operation failed: " + failure);
        this.failure = Objects.requireNonNull(failure, "failure");
    }

    static LendingOperationException from(ReservationRuleViolation violation) {
        var result = new LendingOperationException(LendingFailure.valueOf(violation.rule().name()));
        result.initCause(violation);
        return result;
    }

    public LendingFailure failure() {
        return failure;
    }
}
