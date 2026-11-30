-- 工单平台初始结构。表名、列名用 snake_case，由 MyBatis-Plus 映射到驼峰。

CREATE TABLE sys_user
(
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(32)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(32)  NOT NULL,
    role          VARCHAR(16)  NOT NULL,
    enabled       TINYINT(1)   NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL,
    updated_at    DATETIME     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4;

CREATE TABLE customer
(
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    name          VARCHAR(64)  NOT NULL,
    contact_name  VARCHAR(32)  NULL,
    contact_phone VARCHAR(32)  NULL,
    remark        VARCHAR(255) NULL,
    enabled       TINYINT(1)   NOT NULL DEFAULT 1,
    deleted       TINYINT(1)   NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL,
    updated_at    DATETIME     NOT NULL,
    PRIMARY KEY (id),
    KEY idx_customer_name (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4;

CREATE TABLE ticket
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    ticket_no    VARCHAR(32)  NULL,
    title        VARCHAR(120) NOT NULL,
    description  TEXT         NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    priority     VARCHAR(16)  NOT NULL,
    category     VARCHAR(16)  NOT NULL,
    customer_id  BIGINT       NOT NULL,
    requester_id BIGINT       NOT NULL,
    assignee_id  BIGINT       NULL,
    resolution   VARCHAR(2000) NULL,
    version      INT          NOT NULL DEFAULT 0,
    created_at   DATETIME     NOT NULL,
    updated_at   DATETIME     NOT NULL,
    resolved_at  DATETIME     NULL,
    closed_at    DATETIME     NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ticket_no (ticket_no),
    KEY idx_ticket_status (status),
    KEY idx_ticket_requester (requester_id, created_at),
    KEY idx_ticket_assignee (assignee_id, status),
    KEY idx_ticket_customer (customer_id),
    KEY idx_ticket_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4;

CREATE TABLE ticket_activity
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    ticket_id   BIGINT       NOT NULL,
    type        VARCHAR(16)  NOT NULL,
    from_status VARCHAR(16)  NULL,
    to_status   VARCHAR(16)  NULL,
    operator_id BIGINT       NOT NULL,
    note        VARCHAR(1000) NULL,
    created_at  DATETIME     NOT NULL,
    PRIMARY KEY (id),
    KEY idx_activity_ticket (ticket_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4;
