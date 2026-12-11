package io.github.bagpiper1458.cryptoflow.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Entity
@Table(name = "crypto_operations")
public class CryptoOperation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(
        name = "operation_type",
        nullable = false,
        length = 16,
        updatable = false
    )
    private OperationType operationType;

    @Column(
        name = "created_at",
        nullable = false,
        updatable = false
    )
    private LocalDateTime createdAt;

    protected CryptoOperation() {
        // Required by JPA.
    }

    public CryptoOperation(
            OperationType operationType,
            LocalDateTime createdAt) {

        this.operationType = Objects.requireNonNull(
            operationType, "operationType must not be null"
        );

        this.createdAt = Objects.requireNonNull(
            createdAt, "createdAt must not be null"
        ).truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public OperationType getOperationType() {
        return operationType;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}