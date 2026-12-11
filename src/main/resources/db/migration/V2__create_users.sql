CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,

    username VARCHAR(64)
        CHARACTER SET ascii
        COLLATE ascii_bin
        NOT NULL,

    password_hash VARCHAR(255)
        CHARACTER SET ascii
        COLLATE ascii_bin
        NOT NULL,

    created_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT uk_users_username
        UNIQUE (username)

) ENGINE=InnoDB;