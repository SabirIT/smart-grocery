-- Idempotent initial roles and default store configuration

INSERT IGNORE INTO roles (id, name, description) VALUES
(1, 'ROLE_ADMIN', 'Store owner with full access to inventory, purchases, financials, reports, and user management'),
(2, 'ROLE_STAFF', 'Store staff with access to product registration, OCR verification, batch lookup, and billing');

INSERT IGNORE INTO store_settings (id, store_name, near_expiry_days, default_tax_percent) VALUES
(1, 'Smart Grocery Store', 30, 5.00);
