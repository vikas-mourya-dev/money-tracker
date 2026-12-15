-- Money Tracker initial schema. Amounts are NUMERIC(19,4); ids are UUIDs; times are UTC timestamptz.

-- ---------- Identity and access ----------
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(320) NOT NULL,
    password_hash   VARCHAR(255),
    full_name       VARCHAR(150) NOT NULL,
    email_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LOCKED', 'DISABLED')),
    base_currency   CHAR(3)      NOT NULL DEFAULT 'INR',
    timezone        VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    failed_logins   INT          NOT NULL DEFAULT 0,
    token_version   INT          NOT NULL DEFAULT 0,
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at      TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE user_identities (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    provider          VARCHAR(20)  NOT NULL CHECK (provider IN ('GOOGLE')),
    provider_subject  VARCHAR(255) NOT NULL,
    email             VARCHAR(320) NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_subject)
);
CREATE INDEX ix_user_identities_user ON user_identities (user_id);

CREATE TABLE roles (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name         VARCHAR(50)  NOT NULL UNIQUE,
    description  VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE permissions (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name         VARCHAR(100) NOT NULL UNIQUE,
    description  VARCHAR(255)
);

CREATE TABLE role_permissions (
    role_id        UUID NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission_id  UUID NOT NULL REFERENCES permissions (id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_roles (
    user_id  UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id  UUID NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash   VARCHAR(128) NOT NULL UNIQUE,
    family_id    UUID         NOT NULL,
    device_name  VARCHAR(120),
    expires_at   TIMESTAMPTZ  NOT NULL,
    revoked_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id);

CREATE TABLE verification_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(20)  NOT NULL CHECK (type IN ('EMAIL_VERIFY', 'PASSWORD_RESET')),
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ  NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_verification_tokens_user ON verification_tokens (user_id);

-- ---------- Money ----------
CREATE TABLE accounts (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name             VARCHAR(100)  NOT NULL,
    type             VARCHAR(20)   NOT NULL CHECK (type IN ('CASH', 'BANK', 'CARD', 'WALLET', 'LOAN', 'INVESTMENT')),
    currency         CHAR(3)       NOT NULL,
    opening_balance  NUMERIC(19,4) NOT NULL DEFAULT 0,
    current_balance  NUMERIC(19,4) NOT NULL DEFAULT 0,
    icon             VARCHAR(50),
    color            VARCHAR(9),
    archived         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    deleted_at       TIMESTAMPTZ
);
CREATE INDEX ix_accounts_user ON accounts (user_id);
CREATE UNIQUE INDEX ux_accounts_user_name ON accounts (user_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID REFERENCES users (id) ON DELETE CASCADE,   -- NULL = system default category
    parent_id   UUID REFERENCES categories (id) ON DELETE SET NULL,
    name        VARCHAR(100) NOT NULL,
    type        VARCHAR(10)  NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    icon        VARCHAR(50),
    color       VARCHAR(9),
    archived    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_categories_user ON categories (user_id);
CREATE UNIQUE INDEX ux_categories_system_name ON categories (type, lower(name)) WHERE user_id IS NULL;
CREATE UNIQUE INDEX ux_categories_user_name ON categories (user_id, type, lower(name)) WHERE user_id IS NOT NULL;

CREATE TABLE user_preferences (
    user_id                          UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    default_source_account_id        UUID REFERENCES accounts (id) ON DELETE SET NULL,
    default_destination_account_id   UUID REFERENCES accounts (id) ON DELETE SET NULL,
    default_expense_category_id      UUID REFERENCES categories (id) ON DELETE SET NULL,
    default_income_category_id       UUID REFERENCES categories (id) ON DELETE SET NULL,
    notify_budget_alerts             BOOLEAN       NOT NULL DEFAULT TRUE,
    notify_large_transaction_above   NUMERIC(19,4),
    notify_low_balance               BOOLEAN       NOT NULL DEFAULT TRUE,
    notify_new_device_login          BOOLEAN       NOT NULL DEFAULT TRUE,
    summary_email_frequency          VARCHAR(10)   NOT NULL DEFAULT 'MONTHLY' CHECK (summary_email_frequency IN ('NONE', 'WEEKLY', 'MONTHLY')),
    updated_at                       TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE recurring_rules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type                    VARCHAR(10)   NOT NULL CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER')),
    amount                  NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency                CHAR(3)       NOT NULL,
    source_account_id       UUID REFERENCES accounts (id) ON DELETE CASCADE,
    destination_account_id  UUID REFERENCES accounts (id) ON DELETE CASCADE,
    category_id             UUID REFERENCES categories (id) ON DELETE SET NULL,
    payee                   VARCHAR(150),
    note                    VARCHAR(500),
    frequency               VARCHAR(10)   NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
    interval_count          INT           NOT NULL DEFAULT 1 CHECK (interval_count > 0),
    next_run_at             TIMESTAMPTZ   NOT NULL,
    end_at                  TIMESTAMPTZ,
    active                  BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_recurring_rules_due ON recurring_rules (next_run_at) WHERE active;

CREATE TABLE transactions (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type                    VARCHAR(10)   NOT NULL CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER')),
    amount                  NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency                CHAR(3)       NOT NULL,
    source_account_id       UUID REFERENCES accounts (id),
    destination_account_id  UUID REFERENCES accounts (id),
    category_id             UUID REFERENCES categories (id) ON DELETE SET NULL,
    recurring_rule_id       UUID REFERENCES recurring_rules (id) ON DELETE SET NULL,
    occurred_at             TIMESTAMPTZ   NOT NULL,
    payee                   VARCHAR(150),
    note                    VARCHAR(500),
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    deleted_at              TIMESTAMPTZ,
    -- INCOME: money arrives in a destination. EXPENSE: money leaves a source. TRANSFER: both, and they differ.
    CONSTRAINT ck_transactions_accounts CHECK (
        (type = 'INCOME'   AND source_account_id IS NULL     AND destination_account_id IS NOT NULL) OR
        (type = 'EXPENSE'  AND source_account_id IS NOT NULL AND destination_account_id IS NULL) OR
        (type = 'TRANSFER' AND source_account_id IS NOT NULL AND destination_account_id IS NOT NULL
                           AND source_account_id <> destination_account_id)
    )
);
CREATE INDEX ix_transactions_user_time ON transactions (user_id, occurred_at DESC) WHERE deleted_at IS NULL;
CREATE INDEX ix_transactions_user_category_time ON transactions (user_id, category_id, occurred_at) WHERE deleted_at IS NULL;
CREATE INDEX ix_transactions_source ON transactions (user_id, source_account_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_transactions_destination ON transactions (user_id, destination_account_id) WHERE deleted_at IS NULL;

CREATE TABLE tags (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name        VARCHAR(50) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_tags_user_name ON tags (user_id, lower(name));

CREATE TABLE transaction_tags (
    transaction_id  UUID NOT NULL REFERENCES transactions (id) ON DELETE CASCADE,
    tag_id          UUID NOT NULL REFERENCES tags (id) ON DELETE CASCADE,
    PRIMARY KEY (transaction_id, tag_id)
);

CREATE TABLE attachments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id  UUID         NOT NULL REFERENCES transactions (id) ON DELETE CASCADE,
    file_key        VARCHAR(500) NOT NULL,
    file_name       VARCHAR(255) NOT NULL,
    content_type    VARCHAR(100) NOT NULL,
    size_bytes      BIGINT       NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_attachments_transaction ON attachments (transaction_id);

CREATE TABLE budgets (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id              UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id          UUID REFERENCES categories (id) ON DELETE CASCADE,  -- NULL = overall budget
    period               VARCHAR(10)   NOT NULL CHECK (period IN ('WEEKLY', 'MONTHLY', 'YEARLY')),
    amount               NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency             CHAR(3)       NOT NULL,
    alert_threshold_pct  SMALLINT      NOT NULL DEFAULT 80 CHECK (alert_threshold_pct BETWEEN 1 AND 100),
    active               BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_budgets_user ON budgets (user_id);

CREATE TABLE savings_goals (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name               VARCHAR(100)  NOT NULL,
    target_amount      NUMERIC(19,4) NOT NULL CHECK (target_amount > 0),
    currency           CHAR(3)       NOT NULL,
    target_date        DATE,
    linked_account_id  UUID REFERENCES accounts (id) ON DELETE SET NULL,
    achieved_at        TIMESTAMPTZ,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_savings_goals_user ON savings_goals (user_id);

-- ---------- Notifications and audit ----------
CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(40) NOT NULL,
    channel     VARCHAR(10) NOT NULL CHECK (channel IN ('EMAIL', 'IN_APP', 'PUSH')),
    status      VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    payload     JSONB       NOT NULL DEFAULT '{}'::jsonb,
    attempts    INT         NOT NULL DEFAULT 0,
    last_error  VARCHAR(1000),
    sent_at     TIMESTAMPTZ,
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_notifications_user ON notifications (user_id, created_at DESC);
CREATE INDEX ix_notifications_outbox ON notifications (created_at) WHERE status = 'PENDING';

CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    actor_id    UUID REFERENCES users (id) ON DELETE SET NULL,
    action      VARCHAR(60)  NOT NULL,
    entity      VARCHAR(60),
    entity_id   VARCHAR(64),
    details     JSONB,
    ip          VARCHAR(45),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_log_actor ON audit_log (actor_id, created_at DESC);
