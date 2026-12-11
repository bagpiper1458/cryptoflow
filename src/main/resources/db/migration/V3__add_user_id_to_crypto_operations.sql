ALTER TABLE crypto_operations

    ADD COLUMN user_id BIGINT NULL,

    ADD INDEX idx_crypto_operations_user_created_id
        (user_id, created_at, id),

    ADD INDEX idx_crypto_operations_user_type
        (user_id, operation_type),

    ADD CONSTRAINT fk_crypto_operations_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT;