-- Initial Schema Migration for MySQL / MariaDB

CREATE TABLE IF NOT EXISTS inventory_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(255) NOT NULL UNIQUE,
    quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    reorder_threshold INT DEFAULT 10,
    warehouse_location VARCHAR(255),
    updated_at DATETIME,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS inventory_reservation_units (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(255) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'AVAILABLE',
    reservation_id VARCHAR(255),
    reserved_at DATETIME,
    expires_at DATETIME,
    created_at DATETIME NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_res_unit_sku_status ON inventory_reservation_units(sku, status);
CREATE INDEX idx_res_unit_res_id ON inventory_reservation_units(reservation_id);
CREATE INDEX idx_res_unit_expires ON inventory_reservation_units(status, expires_at);
CREATE INDEX idx_res_unit_created ON inventory_reservation_units(status, created_at);

CREATE TABLE IF NOT EXISTS inventory_reservations (
    id VARCHAR(255) PRIMARY KEY,
    sku VARCHAR(255) NOT NULL,
    quantity INT NOT NULL,
    status VARCHAR(50) NOT NULL,
    created_at DATETIME NOT NULL,
    expires_at DATETIME,
    claimed_at DATETIME,
    payment_reference VARCHAR(255),
    reserved_by_user VARCHAR(100),
    owner_service_id VARCHAR(100),
    allocation_strategy VARCHAR(64) DEFAULT 'UNIT_POOL_SKIP_LOCKED',
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_inv_res_sku ON inventory_reservations(sku);
CREATE INDEX idx_inv_res_status ON inventory_reservations(status);
CREATE INDEX idx_reservation_user ON inventory_reservations(reserved_by_user);

CREATE TABLE IF NOT EXISTS stock_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(255) NOT NULL,
    quantity_change INT NOT NULL DEFAULT 0,
    transaction_type VARCHAR(100) NOT NULL DEFAULT 'ADJUSTMENT',
    reference_id VARCHAR(255),
    timestamp DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_stock_tx_sku ON stock_transactions(sku);

CREATE TABLE IF NOT EXISTS outbox_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME NOT NULL,
    sent_at DATETIME,
    retry_count INT NOT NULL DEFAULT 0
);

CREATE INDEX idx_outbox_status_created ON outbox_events(status, created_at);

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS permissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS role_permissions (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
    CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS user_feedback_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    original_query VARCHAR(1000) NOT NULL,
    user_correction VARCHAR(1000),
    corrected_intent VARCHAR(100) NOT NULL,
    sort_field VARCHAR(50),
    sort_order VARCHAR(10),
    rating VARCHAR(20),
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS stock_positions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(255) NOT NULL,
    location_id VARCHAR(255) NOT NULL,
    lot_id VARCHAR(255) NOT NULL DEFAULT 'DEFAULT',
    on_hand_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    safety_stock_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_stock_pos_sku_loc_lot UNIQUE (sku, location_id, lot_id)
);

CREATE INDEX idx_stock_pos_sku ON stock_positions(sku);
CREATE INDEX idx_stock_pos_loc ON stock_positions(location_id);

CREATE TABLE IF NOT EXISTS stock_position_buckets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(255) NOT NULL,
    location_id VARCHAR(255) NOT NULL,
    bucket_id INT NOT NULL,
    on_hand_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    safety_stock_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_stock_bucket_sku_loc_bkt UNIQUE (sku, location_id, bucket_id)
);

CREATE INDEX idx_stock_bucket_sku_loc ON stock_position_buckets(sku, location_id);

CREATE TABLE IF NOT EXISTS suppliers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(128) NOT NULL,
    contact_email VARCHAR(128),
    lead_time_days INT DEFAULT 7,
    active BOOLEAN DEFAULT TRUE,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_supplier_code ON suppliers(code);

CREATE TABLE IF NOT EXISTS locations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(128) NOT NULL,
    type VARCHAR(64) DEFAULT 'WAREHOUSE',
    capacity INT DEFAULT 10000
);

CREATE INDEX idx_location_code ON locations(code);

CREATE TABLE IF NOT EXISTS purchase_orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_number VARCHAR(64) NOT NULL UNIQUE,
    supplier_code VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    expected_delivery_date DATETIME
);

CREATE INDEX idx_po_number ON purchase_orders(order_number);
CREATE INDEX idx_po_status ON purchase_orders(status);

CREATE TABLE IF NOT EXISTS purchase_order_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    purchase_order_id BIGINT,
    sku VARCHAR(64) NOT NULL,
    ordered_quantity INT NOT NULL DEFAULT 1,
    received_quantity INT NOT NULL DEFAULT 0,
    unit_cost DOUBLE DEFAULT 0.0,
    CONSTRAINT fk_poi_po FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS shedlock (
    name VARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until DATETIME(3) NOT NULL,
    locked_at DATETIME(3) NOT NULL,
    locked_by VARCHAR(255) NOT NULL
);
