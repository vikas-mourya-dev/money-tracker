-- Messages from the app's Help and support screen.
CREATE TABLE support_tickets (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    kind         VARCHAR(10)   NOT NULL CHECK (kind IN ('QUESTION', 'BUG', 'FEATURE')),
    subject      VARCHAR(120)  NOT NULL,
    message      VARCHAR(4000) NOT NULL,
    app_version  VARCHAR(40),
    device       VARCHAR(120),
    logs         TEXT,
    status       VARCHAR(10)   NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_support_tickets_user ON support_tickets (user_id, created_at DESC);
CREATE INDEX ix_support_tickets_status ON support_tickets (status, created_at DESC);

INSERT INTO permissions (name, description) VALUES ('support:manage', 'Read and close support tickets');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name = 'support:manage' WHERE r.name IN ('ADMIN', 'SUPPORT');
