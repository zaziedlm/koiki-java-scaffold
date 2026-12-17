package com.example.equipment.member.application;

/** Safe failure categories shown to the administrator. */
public enum MemberFailure {
    /** Email, display name, password policy, or a password found in a breach list. */
    INVALID_INPUT,
    /** The email address is already registered. */
    DUPLICATE_EMAIL,
    NOT_FOUND,
    /** Someone else changed the user in the meantime. */
    CONCURRENT_MODIFICATION,
    /** An administrator may not remove their own administrator role or disable themselves. */
    SELF_LOCKOUT,
    /** The breach check or session store could not be reached. */
    DEPENDENCY_FAILURE
}
