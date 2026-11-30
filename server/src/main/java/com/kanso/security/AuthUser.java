package com.kanso.security;

import com.kanso.domain.Role;

/** Principal stored in the security context for an authenticated request. */
public record AuthUser(Long id, String email, Role role) {}
