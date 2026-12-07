-- Smart Grocery MySQL 8.0 Schema (Idempotent for Spring SQL Init)

CREATE TABLE IF NOT EXISTS roles (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(30) NOT NULL UNIQUE,
    description VARCHAR(150)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS users (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name     VARCHAR(100) NOT NULL,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    email         VARCHAR(120) NOT NULL UNIQUE,
    phone         VARCHAR(20),
    password_hash VARCHAR(255) NOT NULL,
    active        TINYINT(1)   NOT NULL DEFAULT 1,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_users_active (active)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS store_settings (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_name           VARCHAR(120) NOT NULL,
    address              VARCHAR(255),
    phone                VARCHAR(20),
    gstin                VARCHAR(20),
    near_expiry_days     INT          NOT NULL DEFAULT 30,
    default_tax_percent  DECIMAL(5,2) NOT NULL DEFAULT 5.00,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_near_expiry CHECK (near_expiry_days > 0),
    CONSTRAINT chk_default_tax CHECK (default_tax_percent >= 0 AND default_tax_percent <= 100)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS categories (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    name             VARCHAR(80)  NOT NULL UNIQUE,
    description      VARCHAR(255),
    default_tax_rate DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    active           TINYINT(1)   NOT NULL DEFAULT 1,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_cat_tax CHECK (default_tax_rate >= 0 AND default_tax_rate <= 100)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS products (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id         BIGINT       NOT NULL,
    name                VARCHAR(150) NOT NULL,
    brand               VARCHAR(100) NOT NULL,
    barcode             VARCHAR(64)  NOT NULL UNIQUE,
    description         TEXT,
    unit                VARCHAR(20)  NOT NULL,
    tax_rate            DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    min_stock_threshold INT          NOT NULL DEFAULT 10,
    image_path          VARCHAR(255),
    active              TINYINT(1)   NOT NULL DEFAULT 1,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_prod_category FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE RESTRICT,
    CONSTRAINT chk_prod_tax CHECK (tax_rate >= 0 AND tax_rate <= 100),
    CONSTRAINT chk_prod_min_stock CHECK (min_stock_threshold >= 0),
    INDEX idx_products_name (name),
    INDEX idx_products_brand (brand),
    INDEX idx_products_category_active (category_id, active)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS product_batches (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id         BIGINT        NOT NULL,
    lot_number         VARCHAR(64)   NOT NULL,
    manufacturing_date DATE,
    expiry_date        DATE          NOT NULL,
    mrp                DECIMAL(12,2) NOT NULL,
    selling_price      DECIMAL(12,2) NOT NULL,
    purchase_cost      DECIMAL(12,2) NOT NULL,
    received_quantity  INT           NOT NULL,
    available_quantity INT           NOT NULL,
    damaged_quantity   INT           NOT NULL DEFAULT 0,
    expired_quantity   INT           NOT NULL DEFAULT 0,
    returned_quantity  INT           NOT NULL DEFAULT 0,
    qr_token           CHAR(36)      NOT NULL UNIQUE,
    active             TINYINT(1)    NOT NULL DEFAULT 1,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_batch_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT,
    CONSTRAINT uq_product_lot_expiry UNIQUE (product_id, lot_number, expiry_date),
    CONSTRAINT chk_batch_mrp CHECK (mrp >= 0),
    CONSTRAINT chk_batch_sell_price CHECK (selling_price >= 0 AND selling_price <= mrp),
    CONSTRAINT chk_batch_cost CHECK (purchase_cost >= 0),
    CONSTRAINT chk_batch_qty CHECK (
        received_quantity > 0
        AND available_quantity >= 0
        AND damaged_quantity >= 0
        AND expired_quantity >= 0
        AND returned_quantity >= 0
    ),
    INDEX idx_batch_fefo (product_id, active, expiry_date, available_quantity),
    INDEX idx_batch_expiry (expiry_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ocr_records (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    uploaded_by             BIGINT       NOT NULL,
    image_path              VARCHAR(255) NOT NULL,
    original_filename       VARCHAR(180) NOT NULL,
    content_type            VARCHAR(60)  NOT NULL,
    file_size_bytes         BIGINT       NOT NULL,
    raw_ocr_text            TEXT,
    extracted_product_name  VARCHAR(150),
    extracted_brand         VARCHAR(100),
    extracted_mfg_date      DATE,
    extracted_expiry_date   DATE,
    extracted_mrp           DECIMAL(12,2),
    extracted_lot_number    VARCHAR(64),
    extracted_barcode       VARCHAR(64),
    confidence_score        DECIMAL(5,2),
    status                  ENUM('PENDING', 'VERIFIED', 'FAILED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
    error_message           VARCHAR(255),
    linked_product_id       BIGINT,
    linked_batch_id         BIGINT,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    verified_at             TIMESTAMP    NULL,
    CONSTRAINT fk_ocr_user FOREIGN KEY (uploaded_by) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ocr_prod FOREIGN KEY (linked_product_id) REFERENCES products(id) ON DELETE SET NULL,
    CONSTRAINT fk_ocr_batch FOREIGN KEY (linked_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL,
    INDEX idx_ocr_status (status, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS suppliers (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    name           VARCHAR(120) NOT NULL,
    contact_number VARCHAR(20)  NOT NULL,
    email          VARCHAR(120),
    address        VARCHAR(255),
    active         TINYINT(1)   NOT NULL DEFAULT 1,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_supplier_name (name),
    INDEX idx_supplier_phone (contact_number)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS purchases (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    purchase_number       VARCHAR(40)   NOT NULL UNIQUE,
    supplier_id           BIGINT        NOT NULL,
    supplier_invoice_no   VARCHAR(60),
    purchase_date         DATE          NOT NULL,
    total_amount          DECIMAL(12,2) NOT NULL,
    status                ENUM('DRAFT', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
    notes                 VARCHAR(255),
    created_by            BIGINT        NOT NULL,
    created_at            TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pur_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pur_user FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pur_total CHECK (total_amount >= 0),
    INDEX idx_pur_supplier_date (supplier_id, purchase_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS purchase_items (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    purchase_id      BIGINT        NOT NULL,
    product_batch_id BIGINT        NOT NULL,
    quantity         INT           NOT NULL,
    unit_cost        DECIMAL(12,2) NOT NULL,
    line_total       DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_pi_purchase FOREIGN KEY (purchase_id) REFERENCES purchases(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pi_batch FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pi_qty CHECK (quantity > 0),
    CONSTRAINT chk_pi_cost CHECK (unit_cost >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS stock_movements (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_batch_id BIGINT NOT NULL,
    movement_type    ENUM(
        'PURCHASE',
        'SALE',
        'RETURN_RESELLABLE',
        'RETURN_DAMAGED',
        'RETURN_EXPIRED',
        'DAMAGE',
        'EXPIRY_WRITE_OFF',
        'ADJUSTMENT'
    ) NOT NULL,
    quantity_delta   INT         NOT NULL,
    balance_after    INT         NOT NULL,
    reference_type   VARCHAR(30) NOT NULL,
    reference_id     BIGINT      NULL,
    remarks          VARCHAR(255),
    performed_by     BIGINT      NOT NULL,
    created_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sm_batch FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE RESTRICT,
    CONSTRAINT fk_sm_user FOREIGN KEY (performed_by) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_sm_balance CHECK (balance_after >= 0),
    INDEX idx_sm_batch_time (product_batch_id, created_at),
    INDEX idx_sm_ref (reference_type, reference_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS customers (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    name              VARCHAR(120) NOT NULL,
    phone             VARCHAR(20)  NOT NULL UNIQUE,
    address           VARCHAR(255),
    registration_date DATE         NOT NULL,
    active            TINYINT(1)   NOT NULL DEFAULT 1,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_cust_name (name)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS sales (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    invoice_number  VARCHAR(40)   NOT NULL UNIQUE,
    idempotency_key CHAR(36)      NOT NULL UNIQUE,
    customer_id     BIGINT        NULL,
    cashier_id      BIGINT        NOT NULL,
    subtotal        DECIMAL(12,2) NOT NULL,
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_amount      DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    grand_total     DECIMAL(12,2) NOT NULL,
    sale_status     ENUM('COMPLETED', 'PARTIALLY_RETURNED', 'FULLY_RETURNED') NOT NULL DEFAULT 'COMPLETED',
    sale_date       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sale_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE RESTRICT,
    CONSTRAINT fk_sale_cashier FOREIGN KEY (cashier_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_sale_amounts CHECK (
        subtotal >= 0 AND discount_amount >= 0 AND tax_amount >= 0 AND grand_total >= 0
    ),
    INDEX idx_sales_date (sale_date),
    INDEX idx_sales_customer (customer_id, sale_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS sale_items (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    sale_id             BIGINT        NOT NULL,
    product_batch_id    BIGINT        NOT NULL,
    quantity            INT           NOT NULL,
    unit_mrp            DECIMAL(12,2) NOT NULL,
    unit_selling_price  DECIMAL(12,2) NOT NULL,
    unit_cost_snapshot  DECIMAL(12,2) NOT NULL,
    tax_rate_snapshot   DECIMAL(5,2)  NOT NULL,
    discount_amount     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_amount          DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    line_total          DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_si_sale FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT,
    CONSTRAINT fk_si_batch FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE RESTRICT,
    CONSTRAINT chk_si_qty CHECK (quantity > 0),
    CONSTRAINT chk_si_prices CHECK (unit_mrp >= 0 AND unit_selling_price >= 0 AND unit_cost_snapshot >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS product_returns (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    return_number       VARCHAR(40)   NOT NULL UNIQUE,
    sale_id             BIGINT        NOT NULL,
    processed_by        BIGINT        NOT NULL,
    total_refund_amount DECIMAL(12,2) NOT NULL,
    reason              VARCHAR(255)  NOT NULL,
    status              ENUM('COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'COMPLETED',
    return_date         TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ret_sale FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ret_user FOREIGN KEY (processed_by) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_ret_amount CHECK (total_refund_amount >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS return_items (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_return_id BIGINT        NOT NULL,
    sale_item_id      BIGINT        NOT NULL,
    quantity          INT           NOT NULL,
    item_condition    ENUM('RESELLABLE', 'DAMAGED', 'EXPIRED') NOT NULL,
    refund_amount     DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_ri_return FOREIGN KEY (product_return_id) REFERENCES product_returns(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ri_sale_item FOREIGN KEY (sale_item_id) REFERENCES sale_items(id) ON DELETE RESTRICT,
    CONSTRAINT chk_ri_qty CHECK (quantity > 0),
    CONSTRAINT chk_ri_refund CHECK (refund_amount >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS payments (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    party_type            ENUM('CUSTOMER', 'SUPPLIER') NOT NULL,
    direction             ENUM('INBOUND', 'OUTBOUND')  NOT NULL,
    customer_id           BIGINT        NULL,
    supplier_id           BIGINT        NULL,
    amount                DECIMAL(12,2) NOT NULL,
    payment_method        ENUM('CASH', 'UPI', 'BANK_TRANSFER', 'CREDIT_ADJUSTMENT') NOT NULL,
    transaction_reference VARCHAR(100),
    notes                 VARCHAR(255),
    payment_date          TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    recorded_by           BIGINT        NOT NULL,
    CONSTRAINT fk_pay_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pay_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pay_user FOREIGN KEY (recorded_by) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pay_amount CHECK (amount > 0),
    CONSTRAINT chk_pay_owner CHECK (
        (party_type = 'CUSTOMER' AND customer_id IS NOT NULL AND supplier_id IS NULL)
        OR
        (party_type = 'SUPPLIER' AND supplier_id IS NOT NULL AND customer_id IS NULL)
    ),
    INDEX idx_pay_customer (customer_id, payment_date),
    INDEX idx_pay_supplier (supplier_id, payment_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS payment_allocations (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id       BIGINT        NOT NULL,
    sale_id          BIGINT        NULL,
    purchase_id      BIGINT        NULL,
    allocated_amount DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_pa_payment FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pa_sale FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pa_purchase FOREIGN KEY (purchase_id) REFERENCES purchases(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pa_amount CHECK (allocated_amount > 0),
    CONSTRAINT chk_pa_target CHECK (
        (sale_id IS NOT NULL AND purchase_id IS NULL)
        OR
        (sale_id IS NULL AND purchase_id IS NOT NULL)
    )
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS audit_logs (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NULL,
    action      VARCHAR(60)  NOT NULL,
    entity_name VARCHAR(60)  NOT NULL,
    entity_id   BIGINT       NULL,
    details     TEXT,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_audit_time (created_at),
    INDEX idx_audit_entity (entity_name, entity_id)
) ENGINE=InnoDB;
