-- Initial Schema Migration for SQL Server

CREATE TABLE inventory_items (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    sku NVARCHAR(255) NOT NULL UNIQUE,
    quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    reorder_threshold INT DEFAULT 10,
    warehouse_location NVARCHAR(255),
    updated_at DATETIMEOFFSET,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE inventory_reservation_units (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    sku NVARCHAR(255) NOT NULL,
    status NVARCHAR(50) NOT NULL DEFAULT 'AVAILABLE',
    reservation_id NVARCHAR(255),
    reserved_at DATETIMEOFFSET,
    expires_at DATETIMEOFFSET,
    created_at DATETIMEOFFSET NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_res_unit_sku_status ON inventory_reservation_units(sku, status);
CREATE INDEX idx_res_unit_res_id ON inventory_reservation_units(reservation_id);
CREATE INDEX idx_res_unit_expires ON inventory_reservation_units(status, expires_at);
CREATE INDEX idx_res_unit_created ON inventory_reservation_units(status, created_at);

CREATE TABLE inventory_reservations (
    id NVARCHAR(255) PRIMARY KEY,
    sku NVARCHAR(255) NOT NULL,
    quantity INT NOT NULL,
    status NVARCHAR(50) NOT NULL,
    created_at DATETIMEOFFSET NOT NULL,
    expires_at DATETIMEOFFSET,
    claimed_at DATETIMEOFFSET,
    payment_reference NVARCHAR(255),
    reserved_by_user NVARCHAR(100),
    owner_service_id NVARCHAR(100),
    allocation_strategy NVARCHAR(64) DEFAULT 'UNIT_POOL_SKIP_LOCKED',
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_inv_res_sku ON inventory_reservations(sku);
CREATE INDEX idx_inv_res_status ON inventory_reservations(status);
CREATE INDEX idx_reservation_user ON inventory_reservations(reserved_by_user);

CREATE TABLE stock_transactions (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    sku NVARCHAR(255) NOT NULL,
    quantity_change INT NOT NULL DEFAULT 0,
    transaction_type NVARCHAR(100) NOT NULL DEFAULT 'ADJUSTMENT',
    reference_id NVARCHAR(255),
    timestamp DATETIMEOFFSET NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_stock_tx_sku ON stock_transactions(sku);

CREATE TABLE outbox_events (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    aggregate_type NVARCHAR(100) NOT NULL,
    aggregate_id NVARCHAR(255) NOT NULL,
    event_type NVARCHAR(100) NOT NULL,
    payload NVARCHAR(MAX) NOT NULL,
    status NVARCHAR(50) NOT NULL DEFAULT 'PENDING',
    created_at DATETIMEOFFSET NOT NULL,
    sent_at DATETIMEOFFSET,
    retry_count INT NOT NULL DEFAULT 0
);

CREATE INDEX idx_outbox_status_created ON outbox_events(status, created_at);

CREATE TABLE users (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    username NVARCHAR(255) NOT NULL UNIQUE,
    password NVARCHAR(255) NOT NULL,
    enabled BIT NOT NULL DEFAULT 1,
    created_at DATETIMEOFFSET NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIMEOFFSET DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE roles (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    name NVARCHAR(255) NOT NULL UNIQUE,
    description NVARCHAR(255)
);

CREATE TABLE permissions (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    name NVARCHAR(255) NOT NULL UNIQUE,
    description NVARCHAR(255)
);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);

CREATE TABLE role_permissions (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
    CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE
);

CREATE TABLE user_feedback_logs (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    original_query NVARCHAR(1000) NOT NULL,
    user_correction NVARCHAR(1000),
    corrected_intent NVARCHAR(100) NOT NULL,
    sort_field NVARCHAR(50),
    sort_order NVARCHAR(10),
    rating NVARCHAR(20),
    created_at DATETIME2 NOT NULL
);

CREATE TABLE stock_positions (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    sku NVARCHAR(255) NOT NULL,
    location_id NVARCHAR(255) NOT NULL,
    lot_id NVARCHAR(255) NOT NULL DEFAULT 'DEFAULT',
    on_hand_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    safety_stock_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_stock_pos_sku_loc_lot UNIQUE (sku, location_id, lot_id)
);

CREATE INDEX idx_stock_pos_sku ON stock_positions(sku);
CREATE INDEX idx_stock_pos_loc ON stock_positions(location_id);

CREATE TABLE stock_position_buckets (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    sku NVARCHAR(255) NOT NULL,
    location_id NVARCHAR(255) NOT NULL,
    bucket_id INT NOT NULL,
    on_hand_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    safety_stock_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_stock_bucket_sku_loc_bkt UNIQUE (sku, location_id, bucket_id)
);

CREATE INDEX idx_stock_bucket_sku_loc ON stock_position_buckets(sku, location_id);

CREATE TABLE suppliers (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    code NVARCHAR(64) NOT NULL UNIQUE,
    name NVARCHAR(128) NOT NULL,
    contact_email NVARCHAR(128),
    lead_time_days INT DEFAULT 7,
    active BIT DEFAULT 1,
    created_at DATETIMEOFFSET DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_supplier_code ON suppliers(code);

CREATE TABLE locations (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    code NVARCHAR(64) NOT NULL UNIQUE,
    name NVARCHAR(128) NOT NULL,
    type NVARCHAR(64) DEFAULT 'WAREHOUSE',
    capacity INT DEFAULT 10000
);

CREATE INDEX idx_location_code ON locations(code);

CREATE TABLE purchase_orders (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    order_number NVARCHAR(64) NOT NULL UNIQUE,
    supplier_code NVARCHAR(64) NOT NULL,
    status NVARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    created_at DATETIMEOFFSET DEFAULT CURRENT_TIMESTAMP,
    expected_delivery_date DATETIMEOFFSET
);

CREATE INDEX idx_po_number ON purchase_orders(order_number);
CREATE INDEX idx_po_status ON purchase_orders(status);

CREATE TABLE purchase_order_items (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    purchase_order_id BIGINT,
    sku NVARCHAR(64) NOT NULL,
    ordered_quantity INT NOT NULL DEFAULT 1,
    received_quantity INT NOT NULL DEFAULT 0,
    unit_cost FLOAT DEFAULT 0.0,
    CONSTRAINT fk_poi_po FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders(id) ON DELETE CASCADE
);

CREATE TABLE shedlock (
    name NVARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until DATETIMEOFFSET NOT NULL,
    locked_at DATETIMEOFFSET NOT NULL,
    locked_by NVARCHAR(255) NOT NULL
);
