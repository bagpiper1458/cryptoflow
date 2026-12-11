CREATE TABLE crypto_operations (
    id BIGINT NOT NULL AUTO_INCREMENT,

    operation_type VARCHAR(16)
        CHARACTER SET ascii
        COLLATE ascii_bin
        NOT NULL,

    created_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT chk_crypto_operation_type
        CHECK (operation_type IN ('ENCRYPT', 'DECRYPT'))

) ENGINE=InnoDB;