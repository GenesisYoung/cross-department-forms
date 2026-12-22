-- PPW production ledger (PPW生产台帐管理): one row per customer order line, copied from the old ERP.
-- Only the four manual columns and their audit fields are ever written by users.
CREATE TABLE ppw_order (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_key         VARCHAR(32)    NOT NULL UNIQUE,
    order_no           VARCHAR(40)    NOT NULL,
    order_date         DATE,
    customer           VARCHAR(200),
    customer_item      VARCHAR(255),
    product_code       VARCHAR(60),
    description        VARCHAR(500),
    salesperson        VARCHAR(100),
    quantity           DECIMAL(18, 4) NOT NULL,
    due_date           DATE,
    produced_qty       DECIMAL(18, 4) NOT NULL DEFAULT 0,
    has_work_order     BOOLEAN        NOT NULL DEFAULT FALSE,
    -- FALSE once production is finished or the ERP no longer lists the line as open. Manual values are kept.
    active             BOOLEAN        NOT NULL DEFAULT TRUE,
    cycle_time         DECIMAL(18, 4),
    conversion_factor  DECIMAL(18, 4),
    standard_output    DECIMAL(18, 4),
    estimated_hours    DECIMAL(18, 4),
    cycle_updated_at   DATETIME(6),
    manual_updated_at  DATETIME(6),
    manual_updated_by  VARCHAR(100),
    INDEX idx_ppw_active (active, due_date),
    INDEX idx_ppw_product (product_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Single row (id = 1). Also the lock that keeps two app instances from syncing at once.
CREATE TABLE ppw_sync_state (
    id               INT PRIMARY KEY,
    last_attempt_at  DATETIME(6),
    last_success_at  DATETIME(6),
    last_error       VARCHAR(32)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT INTO ppw_sync_state (id) VALUES (1);
