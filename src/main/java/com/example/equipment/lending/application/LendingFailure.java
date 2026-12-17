package com.example.equipment.lending.application;

/** Failure categories shown on the lending screens. */
public enum LendingFailure {
    NOT_FOUND,
    CONCURRENT_MODIFICATION,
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
