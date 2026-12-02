-- EV Supervision Lite — built by Kevin Vavelin, Codetics
-- https://codetics.fr
-- Copyright (c) 2026 Kevin Vavelin, Codetics
-- SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

-- B2B fleets: line managers, cost centres and payroll numbers, and the history of badge holders.
ALTER TABLE app_users DROP CONSTRAINT IF EXISTS app_users_role_check;
ALTER TABLE app_users ADD CONSTRAINT app_users_role_check
    CHECK (role IN ('ADMIN','OPERATOR','VIEWER','DRIVER','MANAGER'));
ALTER TABLE app_users
    ADD COLUMN manager_id uuid,
    ADD COLUMN cost_center varchar(100),
    ADD COLUMN employee_number varchar(50);
CREATE INDEX app_users_manager ON app_users(tenant_id, manager_id);

CREATE TABLE token_assignments (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants(id),
    token_uid varchar(100) NOT NULL,
    from_user_id uuid,
    to_user_id uuid,
    actor_id uuid,
    reason varchar(500),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX token_assignments_token ON token_assignments(tenant_id, token_uid, created_at DESC);

-- Android live updates of a charging session, sent at most once a minute per session.
CREATE TABLE android_live_updates (
    id varchar(80) PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants(id),
    transaction_id integer NOT NULL,
    user_id uuid NOT NULL,
    pushed_at timestamptz,
    finished boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX android_live_updates_created ON android_live_updates(created_at);
