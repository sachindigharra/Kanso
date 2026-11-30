package com.kanso.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "app_users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** Switched off by an admin to block sign-in without deleting the user. */
    @Column(nullable = false)
    private boolean active = true;

    /** False for self-registered users until an admin approves them. Existing rows default to approved. */
    @Column(nullable = false)
    @ColumnDefault("true")
    private boolean approved = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public boolean canSignIn() {
        return active && approved;
    }

    public UserStatus status() {
        if (!approved) {
            return UserStatus.PENDING;
        }
        return active ? UserStatus.ACTIVE : UserStatus.INACTIVE;
    }
}
