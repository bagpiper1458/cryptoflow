package io.github.bagpiper1458.cryptoflow.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
        name = "username",
        nullable = false,
        unique = true,
        length = 64,
        updatable = false
    )
    private String username;

    @Column(
        name = "password_hash",
        nullable = false,
        length = 255
    )
    private String passwordHash;

    @Column(
        name = "created_at",
        nullable = false,
        updatable = false
    )
    private LocalDateTime createdAt;

    protected User() {
        // Required by JPA.
    }

    public User(
            String username,
            String passwordHash,
            LocalDateTime createdAt) {

        this.username = Objects.requireNonNull(
            username, "username must not be null"
        );

        this.passwordHash = Objects.requireNonNull(
            passwordHash, "passwordHash must not be null"
        );

        this.createdAt = Objects.requireNonNull(
            createdAt, "createdAt must not be null"
        ).truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "User[REDACTED]";
    }
}