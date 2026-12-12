-- V42: Supplier Cari Ledger, Outgoing Payments (Cash/Bank/Credit Card/Own Check) & Outgoing Checks

CREATE TABLE IF NOT EXISTS supplier_payments (
    id BIGSERIAL PRIMARY KEY,
    version INTEGER NOT NULL DEFAULT 0,
    payment_no VARCHAR(60) NOT NULL UNIQUE,
    payment_date DATE NOT NULL DEFAULT CURRENT_DATE,
    supplier_id BIGINT REFERENCES suppliers(id),
    payee_name VARCHAR(200),
    invoice_id BIGINT REFERENCES invoices(id),
    payment_method VARCHAR(30) NOT NULL DEFAULT 'BANK_TRANSFER',
    amount NUMERIC(16,2) NOT NULL,
    bank_name VARCHAR(100),
    card_or_account_info VARCHAR(100),
    business_unit VARCHAR(30),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_supplier_payments_supplier ON supplier_payments(supplier_id);
CREATE INDEX IF NOT EXISTS idx_supplier_payments_date ON supplier_payments(payment_date);
CREATE INDEX IF NOT EXISTS idx_supplier_payments_method ON supplier_payments(payment_method);

CREATE TABLE IF NOT EXISTS outgoing_checks (
    id BIGSERIAL PRIMARY KEY,
    payment_id BIGINT REFERENCES supplier_payments(id),
    check_no VARCHAR(60) NOT NULL,
    check_date DATE NOT NULL DEFAULT CURRENT_DATE,
    due_date DATE NOT NULL,
    bank_name VARCHAR(100) NOT NULL,
    supplier_id BIGINT REFERENCES suppliers(id),
    payee_name VARCHAR(200),
    amount NUMERIC(16,2) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ISSUED',
    business_unit VARCHAR(30),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_outgoing_checks_supplier ON outgoing_checks(supplier_id);
CREATE INDEX IF NOT EXISTS idx_outgoing_checks_status ON outgoing_checks(status);
CREATE INDEX IF NOT EXISTS idx_outgoing_checks_due_date ON outgoing_checks(due_date);

CREATE TABLE IF NOT EXISTS supplier_cari_transactions (
    id BIGSERIAL PRIMARY KEY,
    version INTEGER NOT NULL DEFAULT 0,
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
    transaction_date DATE NOT NULL DEFAULT CURRENT_DATE,
    transaction_type VARCHAR(40) NOT NULL DEFAULT 'BORC_DEKONTU',
    document_no VARCHAR(60),
    description VARCHAR(255),
    debit_amount NUMERIC(16,2) NOT NULL DEFAULT 0,
    credit_amount NUMERIC(16,2) NOT NULL DEFAULT 0,
    invoice_id BIGINT REFERENCES invoices(id),
    payment_id BIGINT REFERENCES supplier_payments(id),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_supplier_cari_tx_supplier ON supplier_cari_transactions(supplier_id);
CREATE INDEX IF NOT EXISTS idx_supplier_cari_tx_date ON supplier_cari_transactions(transaction_date);
CREATE INDEX IF NOT EXISTS idx_supplier_cari_tx_invoice ON supplier_cari_transactions(invoice_id);
CREATE INDEX IF NOT EXISTS idx_supplier_cari_tx_payment ON supplier_cari_transactions(payment_id);
