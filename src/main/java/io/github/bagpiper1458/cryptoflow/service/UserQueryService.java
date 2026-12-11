package io.github.bagpiper1458.cryptoflow.service;

import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.bagpiper1458.cryptoflow.dto.user.UserProfileResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationHistoryResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationStatisticsResponse;

import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

/**
 * Provides read-only queries for authenticated users.
 */
@Service
@Transactional(readOnly = true)
public class UserQueryService {

    private final UserRepository userRepository;

    private final CryptoOperationRepository operationRepository;

    public UserQueryService(
            UserRepository userRepository,
            CryptoOperationRepository operationRepository) {

        this.userRepository = userRepository;
        this.operationRepository = operationRepository;
    }

    public Optional<UserProfileResponse> getProfile(
            long userId) {

        return userRepository.findById(userId)
            .map(user -> new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getCreatedAt()
                    .toInstant(ZoneOffset.UTC)
            ));
    }

    public OperationHistoryResponse getOperationHistory(
            long userId,
            int page,
            int size) {

        Page<CryptoOperation> result =
            operationRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(
                    userId,
                    PageRequest.of(page, size)
                );

        List<OperationResponse> operations =
            result.getContent()
                .stream()
                .map(this::toOperationResponse)
                .toList();

        return new OperationHistoryResponse(
            operations,
            result.getNumber(),
            result.getSize(),
            result.getTotalElements(),
            result.getTotalPages(),
            result.hasNext()
        );
    }

    public OperationStatisticsResponse getStatistics(
            long userId) {

        long encryptionCount =
            operationRepository
                .countByUserIdAndOperationType(
                    userId,
                    OperationType.ENCRYPT
                );

        long decryptionCount =
            operationRepository
                .countByUserIdAndOperationType(
                    userId,
                    OperationType.DECRYPT
                );

        return new OperationStatisticsResponse(
            encryptionCount + decryptionCount,
            encryptionCount,
            decryptionCount
        );
    }

    private OperationResponse toOperationResponse(
            CryptoOperation operation) {

        return new OperationResponse(
            operation.getId(),
            operation.getOperationType(),
            operation.getCreatedAt()
                .toInstant(ZoneOffset.UTC)
        );
    }
}