package com.kanso.domain;

/** Account state shown to admins; derived from the user's approved and active flags. */
public enum UserStatus {
    PENDING,
    ACTIVE,
    INACTIVE
}
