package com.kanso.domain;

public enum Phase {
    DESIGN,
    DEVELOPMENT,
    TESTING,
    UAT,
    READY_FOR_DEPLOYMENT,
    DEPLOYED,
    CLOSED;

    /** Deployed and closed Jira are finished work and are never carried forward. */
    public boolean isDone() {
        return this == DEPLOYED || this == CLOSED;
    }

    public boolean isAfter(Phase other) {
        return ordinal() > other.ordinal();
    }
}
