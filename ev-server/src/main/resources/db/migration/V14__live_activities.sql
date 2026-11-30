-- EV Supervision Lite — built by Kevin Vavelin, Codetics
-- https://codetics.fr
-- Copyright (c) 2026 Kevin Vavelin, Codetics
-- SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

CREATE TABLE live_activities (
    token varchar(400) PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants(id),
    user_id uuid NOT NULL,
    transaction_id integer NOT NULL,
    environment varchar(20) NOT NULL,
    pushed_at timestamptz,
    attempts integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX live_activities_user ON live_activities(tenant_id, user_id);
CREATE INDEX live_activities_created ON live_activities(created_at);

CREATE TABLE live_activity_start_tokens (
    token varchar(400) PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants(id),
    user_id uuid NOT NULL,
    environment varchar(20) NOT NULL,
    locale varchar(20),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX live_activity_start_tokens_user ON live_activity_start_tokens(tenant_id, user_id);

CREATE TABLE live_activity_launches (
    id varchar(80) PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES tenants(id),
    transaction_id integer NOT NULL,
    launched_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX live_activity_launches_launched ON live_activity_launches(launched_at);
