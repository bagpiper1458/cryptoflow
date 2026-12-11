package io.github.bagpiper1458.cryptoflow.repository;

import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CryptoOperationRepository
        extends JpaRepository<CryptoOperation, Long> {

    long countByOperationType(OperationType operationType);
}