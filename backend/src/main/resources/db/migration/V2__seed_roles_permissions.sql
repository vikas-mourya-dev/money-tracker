-- Roles and permissions. New users get USER; ADMIN is granted by another admin.
INSERT INTO roles (name, description) VALUES
    ('USER',    'Every signed-up user; full access to their own money data'),
    ('ADMIN',   'Manages users, roles and system settings'),
    ('SUPPORT', 'Read-only access to users and the audit log, no money data');

INSERT INTO permissions (name, description) VALUES
    ('account:read',      'View own money sources'),
    ('account:write',     'Create, edit and archive own money sources'),
    ('transaction:read',  'View own transactions'),
    ('transaction:write', 'Create, edit and delete own transactions'),
    ('category:read',     'View categories'),
    ('category:write',    'Create and edit own categories'),
    ('budget:read',       'View own budgets'),
    ('budget:write',      'Create and edit own budgets'),
    ('report:read',       'View own dashboard and reports'),
    ('user:read',         'View user accounts'),
    ('user:manage',       'Lock, unlock and change roles of users'),
    ('role:manage',       'Create and edit roles and permissions'),
    ('system:read',       'View the audit log and system status');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'account:read', 'account:write', 'transaction:read', 'transaction:write',
    'category:read', 'category:write', 'budget:read', 'budget:write', 'report:read')
WHERE r.name IN ('USER', 'ADMIN');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('user:read', 'user:manage', 'role:manage', 'system:read')
WHERE r.name = 'ADMIN';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('user:read', 'system:read')
WHERE r.name = 'SUPPORT';
