package com.example.equipment.member.application;

import java.util.Objects;
import org.koikifw.identity.IdentityOperationException;

/** Member Use Case failure; the message never contains user data. */
public final class MemberOperationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final MemberFailure failure;

    public MemberOperationException(MemberFailure failure) {
        super("Member operation failed: " + failure);
        this.failure = Objects.requireNonNull(failure, "failure");
    }

    static MemberOperationException from(IdentityOperationException exception) {
        MemberFailure failure = switch (exception.failure()) {
            case INVALID_INPUT -> MemberFailure.INVALID_INPUT;
            case CONFLICT -> MemberFailure.DUPLICATE_EMAIL;
            case NOT_FOUND -> MemberFailure.NOT_FOUND;
            case CONCURRENT_MODIFICATION -> MemberFailure.CONCURRENT_MODIFICATION;
            case DEPENDENCY_FAILURE -> MemberFailure.DEPENDENCY_FAILURE;
        };
        var result = new MemberOperationException(failure);
        result.initCause(exception);
        return result;
    }

    public MemberFailure failure() {
        return failure;
    }
}
