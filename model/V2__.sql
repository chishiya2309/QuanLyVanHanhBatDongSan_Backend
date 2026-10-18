CREATE TABLE accounts
(
    id              UUID         NOT NULL,
    login_name      VARCHAR(255) NOT NULL,
    login_name_norm VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    role            VARCHAR(255) NOT NULL,
    status          VARCHAR(255) NOT NULL,
    created_at      TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT pk_accounts PRIMARY KEY (id)
);

ALTER TABLE accounts
    ADD CONSTRAINT uk_accounts_login_name_norm UNIQUE (login_name_norm);