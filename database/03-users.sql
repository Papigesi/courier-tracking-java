-- Additional database table for security

CREATE TABLE IF NOT EXISTS user (
    user_id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(100) NOT NULL,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    courier_id BIGINT NULL,

    PRIMARY KEY (user_id),

    CONSTRAINT uk_users_username
        UNIQUE (username),

    CONSTRAINT uk_users_courier
        UNIQUE (courier_id),

    CONSTRAINT fk_users_courier
        FOREIGN KEY (courier_id) REFERENCES courier (courier_id)
        ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;