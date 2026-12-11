package io.github.bagpiper1458.cryptoflow.repository;

import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CryptoOperationRepository
        extends JpaRepository<CryptoOperation, Long> {

    long countByOperationType(
        OperationType operationType
    );

    long countByUserId(
        Long userId
    );

    long countByUserIdAndOperationType(
        Long userId,
        OperationType operationType
    );

    Page<CryptoOperation>
        findByUserIdOrderByCreatedAtDescIdDesc(
            Long userId,
            Pageable pageable
        );
}