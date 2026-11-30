package com.kanso.service;

import com.kanso.domain.Jira;
import com.kanso.domain.Role;
import com.kanso.domain.User;
import com.kanso.web.ApiException;
import org.springframework.stereotype.Component;

/** Rules for who may edit the role-specific sections of a Jira. */
@Component
public class JiraAccess {

    /** Admins may edit any section; everyone else must hold the role and be the assigned person. */
    public void requireAssigned(Jira jira, User actor, Role role) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (actor.getRole() != role) {
            throw ApiException.forbidden("Your role cannot update this section");
        }
        User assigned = switch (role) {
            case BUSINESS_ANALYST -> jira.getAssignedBa();
            case DEVELOPER -> jira.getAssignedDeveloper();
            case TESTER -> jira.getAssignedTester();
            default -> null;
        };
        if (assigned == null || !assigned.getId().equals(actor.getId())) {
            throw ApiException.forbidden("Only the assigned person can update this section");
        }
    }
}
