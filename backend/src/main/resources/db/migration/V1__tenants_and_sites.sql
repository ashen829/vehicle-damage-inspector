-- The tenant of the current transaction. The API sets it from the login token.
-- Empty means no tenant, and then no row matches.
CREATE FUNCTION current_tenant() RETURNS uuid
    LANGUAGE sql STABLE PARALLEL SAFE
    RETURN nullif(current_setting('app.tenant_id', true), '')::uuid;

CREATE TABLE tenant (
    tenant_id  uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (length(name) BETWEEN 1 AND 200),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE site (
    tenant_id  uuid        NOT NULL REFERENCES tenant (tenant_id),
    id         uuid        NOT NULL DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (length(name) BETWEEN 1 AND 200),
    time_zone  text        NOT NULL CHECK (length(time_zone) BETWEEN 1 AND 64),
    created_at timestamptz NOT NULL DEFAULT now(),
    -- Starts with the tenant, so that a clash cannot reveal another tenant's rows.
    PRIMARY KEY (tenant_id, id)
);
CREATE UNIQUE INDEX site_name_key ON site (tenant_id, lower(name));

-- FORCE makes the rules apply to the owner of the tables too.
ALTER TABLE tenant ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_only ON tenant USING (tenant_id = current_tenant());

ALTER TABLE site ENABLE ROW LEVEL SECURITY;
ALTER TABLE site FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_only ON site USING (tenant_id = current_tenant());

-- The API cannot create tenants, move a row to another tenant, or delete.
GRANT SELECT ON tenant TO inspector_app;
GRANT SELECT, INSERT, UPDATE (name, time_zone) ON site TO inspector_app;
