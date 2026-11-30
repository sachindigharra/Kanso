package com.kanso.repository;

import com.kanso.domain.Role;
import com.kanso.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRoleAndActiveTrueAndApprovedTrue(Role role);

    /** Users who can sign in, e.g. admins to notify or people who can be assigned to a Jira. */
    default List<User> findActiveByRole(Role role) {
        return findByRoleAndActiveTrueAndApprovedTrue(role);
    }

    List<User> findByActiveTrueAndApprovedTrueOrderByNameAsc();

    long countByApprovedFalse();

    long countByApprovedTrueAndActiveTrue();

    long countByApprovedTrueAndActiveFalse();
}
