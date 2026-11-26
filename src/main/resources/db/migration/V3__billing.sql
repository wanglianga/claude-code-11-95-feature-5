-- 港口服务计费与结算：费率版本、押金、实际靠泊/过磅批次/冷藏进出库、取消责任、可追溯账单（只追加账项）

-- 费率版本：每笔费用都记录当时使用的费率版本，账单可追溯
CREATE TABLE rate_cards (
    id                  BIGSERIAL PRIMARY KEY,
    version             VARCHAR(32)  NOT NULL UNIQUE,
    berth_fee           NUMERIC(14,2) NOT NULL, -- 每个已完成靠泊
    weigh_fee           NUMERIC(14,2) NOT NULL, -- 每个实际过磅批次
    cold_per_ton_day    NUMERIC(14,2) NOT NULL, -- 每吨每天冷藏费
    deposit_per_slot    NUMERIC(14,2) NOT NULL, -- 每个确认时段押金
    no_show_fee         NUMERIC(14,2) NOT NULL, -- 爽约/临近取消违约金
    cancel_cutoff_hours INT           NOT NULL, -- 预约前至少 N 小时取消免罚
    cold_rounding       VARCHAR(16)   NOT NULL DEFAULT 'CEIL_24H',
    active              BOOLEAN       NOT NULL DEFAULT TRUE,
    effective_from      TIMESTAMP     NOT NULL DEFAULT now(),
    created_at          TIMESTAMP     NOT NULL DEFAULT now()
);

-- 已确认时段记录押金；取消/爽约记录责任方；资源释放是退款前置条件
ALTER TABLE appointments ADD COLUMN deposit_status           VARCHAR(24) NOT NULL DEFAULT 'NONE';
ALTER TABLE appointments ADD COLUMN deposit_amount           NUMERIC(14,2) NOT NULL DEFAULT 0;
ALTER TABLE appointments ADD COLUMN deposit_applied_amount   NUMERIC(14,2) NOT NULL DEFAULT 0;
ALTER TABLE appointments ADD COLUMN deposit_refunded_amount  NUMERIC(14,2) NOT NULL DEFAULT 0;
ALTER TABLE appointments ADD COLUMN deposit_retained_amount  NUMERIC(14,2) NOT NULL DEFAULT 0;
ALTER TABLE appointments ADD COLUMN cancel_liability         VARCHAR(24) NOT NULL DEFAULT 'NONE';
ALTER TABLE appointments ADD COLUMN cancel_reason            VARCHAR(32);
ALTER TABLE appointments ADD COLUMN cancelled_at             TIMESTAMP;
ALTER TABLE appointments ADD COLUMN no_show                  BOOLEAN     NOT NULL DEFAULT FALSE;
ALTER TABLE appointments ADD COLUMN berth_completed          BOOLEAN     NOT NULL DEFAULT FALSE;
ALTER TABLE appointments ADD COLUMN berth_completed_at       TIMESTAMP;
ALTER TABLE appointments ADD COLUMN resource_released        BOOLEAN     NOT NULL DEFAULT FALSE;
ALTER TABLE appointments ADD COLUMN resource_released_at     TIMESTAMP;
ALTER TABLE appointments ADD COLUMN rate_card_id             BIGINT REFERENCES rate_cards(id);
ALTER TABLE appointments ADD COLUMN confirmed_at             TIMESTAMP;

-- 计费账项：只追加。idempotency_key 保证同一业务事实不重复记账
CREATE TABLE billing_entries (
    id                BIGSERIAL PRIMARY KEY,
    voyage_id         BIGINT NOT NULL REFERENCES voyages(id),
    appointment_id    BIGINT REFERENCES appointments(id),
    entry_type        VARCHAR(24) NOT NULL,
    amount            NUMERIC(14,2) NOT NULL,
    quantity          NUMERIC(14,4),
    unit_rate         NUMERIC(14,4),
    rate_card_id      BIGINT REFERENCES rate_cards(id),
    rate_version      VARCHAR(32),
    description       VARCHAR(512),
    reference         VARCHAR(128),
    idempotency_key   VARCHAR(160) NOT NULL UNIQUE,
    reverses_entry_id BIGINT REFERENCES billing_entries(id),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP NOT NULL DEFAULT now()
);
CREATE INDEX idx_billing_entries_voyage ON billing_entries (voyage_id, id);
CREATE INDEX idx_billing_entries_appointment ON billing_entries (appointment_id, id);

-- 实际过磅批次：每个批次计一次过磅费
CREATE TABLE weigh_batches (
    id             BIGSERIAL PRIMARY KEY,
    appointment_id BIGINT NOT NULL REFERENCES appointments(id),
    voyage_id      BIGINT NOT NULL REFERENCES voyages(id),
    batch_no       VARCHAR(64) NOT NULL,
    weight_kg      NUMERIC(14,2) NOT NULL,
    ticket_no      VARCHAR(64),
    weighed_at     TIMESTAMP,
    created_at     TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (appointment_id, batch_no)
);
CREATE INDEX idx_weigh_batches_voyage ON weigh_batches (voyage_id, id);

-- 冷藏进出库：出库时按 24 小时整段向上取整计费
CREATE TABLE cold_storage_sessions (
    id             BIGSERIAL PRIMARY KEY,
    appointment_id BIGINT NOT NULL REFERENCES appointments(id),
    voyage_id      BIGINT NOT NULL REFERENCES voyages(id),
    weight_kg      NUMERIC(14,2) NOT NULL,
    in_at          TIMESTAMP NOT NULL,
    out_at         TIMESTAMP,
    status         VARCHAR(16) NOT NULL DEFAULT 'IN_STORAGE',
    segments       INT,
    fee            NUMERIC(14,2),
    created_at     TIMESTAMP NOT NULL DEFAULT now()
);
CREATE INDEX idx_cold_sessions_voyage ON cold_storage_sessions (voyage_id, id);

-- 每个航次一张总账，账单每次重发都会追加一个不可变版本
CREATE TABLE bills (
    id              BIGSERIAL PRIMARY KEY,
    bill_no         VARCHAR(32) NOT NULL UNIQUE,
    voyage_id       BIGINT NOT NULL UNIQUE REFERENCES voyages(id),
    mode            VARCHAR(16) NOT NULL, -- FINAL / INCREMENTAL
    current_version INT NOT NULL DEFAULT 0,
    status          VARCHAR(16) NOT NULL, -- PROVISIONAL / FINAL
    rate_version    VARCHAR(128),
    created_at      TIMESTAMP NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE bill_versions (
    id               BIGSERIAL PRIMARY KEY,
    bill_id          BIGINT NOT NULL REFERENCES bills(id),
    version_no       INT NOT NULL,
    mode             VARCHAR(16) NOT NULL,
    status           VARCHAR(16) NOT NULL,
    rate_version     VARCHAR(128),
    total_charges    NUMERIC(14,2) NOT NULL,
    deposit_held     NUMERIC(14,2) NOT NULL,
    deposit_applied  NUMERIC(14,2) NOT NULL,
    deposit_refunded NUMERIC(14,2) NOT NULL,
    net_receivable   NUMERIC(14,2) NOT NULL,
    entry_watermark  BIGINT,
    note             VARCHAR(512),
    created_at       TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (bill_id, version_no)
);

CREATE TABLE bill_lines (
    id               BIGSERIAL PRIMARY KEY,
    bill_version_id  BIGINT NOT NULL REFERENCES bill_versions(id),
    appointment_id   BIGINT REFERENCES appointments(id),
    line_type        VARCHAR(24) NOT NULL,
    description      VARCHAR(512),
    amount           NUMERIC(14,2) NOT NULL,
    quantity         NUMERIC(14,4),
    unit_rate        NUMERIC(14,4),
    rate_version     VARCHAR(32),
    billing_entry_id BIGINT REFERENCES billing_entries(id)
);
CREATE INDEX idx_bill_lines_version ON bill_lines (bill_version_id, id);

-- 外部支付/退款回执：receipt_no 唯一，重复回执不重复扣退
CREATE TABLE billing_receipts (
    id         BIGSERIAL PRIMARY KEY,
    receipt_no VARCHAR(64) NOT NULL UNIQUE,
    voyage_id  BIGINT NOT NULL REFERENCES voyages(id),
    bill_id    BIGINT REFERENCES bills(id),
    kind       VARCHAR(16) NOT NULL, -- PAY / REFUND
    amount     NUMERIC(14,2) NOT NULL,
    status     VARCHAR(16) NOT NULL, -- RECORDED
    note       VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT now()
);
CREATE INDEX idx_billing_receipts_voyage ON billing_receipts (voyage_id, id);
