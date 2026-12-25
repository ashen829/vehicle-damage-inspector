package com.vehicleinspector;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Rules that every table must follow, now and in later migrations. */
@SpringBootTest
@Import(TestDatabase.class)
class TableRulesTests {

    private static final String BROKEN_RULES =
            """
            WITH t AS (
              SELECT c.* FROM pg_class c
              JOIN pg_namespace n ON n.oid = c.relnamespace
              WHERE n.nspname NOT LIKE 'pg\\_%' AND n.nspname <> 'information_schema'
                AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
                AND c.relname <> 'flyway_schema_history'
            )
            SELECT relname || ': is not a plain table' FROM t WHERE relkind NOT IN ('r', 'p')
            UNION ALL
            SELECT relname || ': has no required tenant_id' FROM t WHERE NOT EXISTS (
              SELECT FROM pg_attribute a WHERE a.attrelid = t.oid AND a.attname = 'tenant_id'
                AND a.attnotnull AND a.atttypid = 'uuid'::regtype)
            UNION ALL
            SELECT relname || ': row security is not forced' FROM t
            WHERE NOT (relrowsecurity AND relforcerowsecurity)
            UNION ALL
            SELECT relname || ': has no policy' FROM t
            WHERE NOT EXISTS (SELECT FROM pg_policy p WHERE p.polrelid = t.oid)
            UNION ALL
            SELECT relname || ': policy ' || p.polname || ' does not check the tenant'
            FROM t JOIN pg_policy p ON p.polrelid = t.oid
            WHERE coalesce(pg_get_expr(p.polqual, p.polrelid), '')
                    <> '(tenant_id = current_tenant())'
              OR coalesce(pg_get_expr(p.polwithcheck, p.polrelid), '(tenant_id = current_tenant())')
                    <> '(tenant_id = current_tenant())'
            UNION ALL
            SELECT relname || ': unique rule ' || i.indexrelid::regclass || ' spans tenants'
            FROM t JOIN pg_index i ON i.indrelid = t.oid AND i.indisunique
            WHERE NOT EXISTS (SELECT FROM pg_attribute a WHERE a.attrelid = t.oid
              AND a.attname = 'tenant_id' AND a.attnum = i.indkey[0])
            UNION ALL
            SELECT relname || ': link ' || k.conname || ' can cross tenants'
            FROM t JOIN pg_constraint k ON k.conrelid = t.oid AND k.contype = 'f'
            WHERE NOT EXISTS (
              SELECT FROM unnest(k.conkey, k.confkey) AS pair (here, there)
              JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = pair.here
              JOIN pg_attribute b ON b.attrelid = k.confrelid AND b.attnum = pair.there
              WHERE a.attname = 'tenant_id' AND b.attname = 'tenant_id')
            """;

    private static final String TABLE =
            "CREATE TABLE bad (tenant_id uuid NOT NULL, id uuid, PRIMARY KEY (tenant_id, id));";
    private static final String FORCED =
            "ALTER TABLE bad ENABLE ROW LEVEL SECURITY; ALTER TABLE bad FORCE ROW LEVEL SECURITY;";
    private static final String POLICY =
            "CREATE POLICY p ON bad USING (tenant_id = current_tenant());";

    @Test
    void everyTableFollowsTheRules() throws SQLException {
        assertThat(brokenRulesAfter("")).isEmpty();
        assertThat(brokenRulesAfter(TABLE + FORCED + POLICY)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    no tenant_id | CREATE TABLE bad (id uuid) | has no required tenant_id
                    optional tenant_id | ALTER TABLE site DROP CONSTRAINT site_pkey; ALTER TABLE site ALTER tenant_id DROP NOT NULL | has no required tenant_id
                    row security off | ALTER TABLE site DISABLE ROW LEVEL SECURITY | row security is not forced
                    owner not forced | ALTER TABLE site NO FORCE ROW LEVEL SECURITY | row security is not forced
                    no policy | DROP POLICY tenant_only ON site | has no policy
                    open policy | CREATE POLICY open ON site USING (true) | does not check the tenant
                    open writes | CREATE POLICY open ON site USING (tenant_id = current_tenant()) WITH CHECK (true) | does not check the tenant
                    unique across tenants | CREATE UNIQUE INDEX leak ON site (name) | spans tenants
                    link across tenants | ALTER TABLE site ADD UNIQUE (tenant_id, name); ALTER TABLE site ADD other uuid REFERENCES tenant (tenant_id) | can cross tenants
                    view | CREATE VIEW bad AS SELECT * FROM site | is not a plain table
                    """)
    void aBrokenRuleIsNoticed(String name, String change, String expected) throws SQLException {
        assertThat(brokenRulesAfter(change)).anyMatch(rule -> rule.contains(expected));
    }

    /** Applies a change, lists the broken rules, and undoes the change. */
    private static List<String> brokenRulesAfter(String change) throws SQLException {
        try (Connection connection = TestDatabase.connect("inspector_migrator");
                Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.execute(change);
            List<String> rules = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery(BROKEN_RULES)) {
                while (rows.next()) {
                    rules.add(rows.getString(1));
                }
            }
            connection.rollback();
            return rules;
        }
    }
}
