package com.vehicleinspector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Tries to cross tenants with the login that the API uses. */
@SpringBootTest
@Import(TestDatabase.class)
class TenantIsolationTests {

    private static final String ADD_SITE =
            "INSERT INTO site (tenant_id, name, time_zone) VALUES (?, ?, 'Asia/Colombo')";

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();
    private Connection app;

    @BeforeEach
    void createTwoTenants() throws SQLException {
        try (Connection migrator = TestDatabase.connect("inspector_migrator")) {
            migrator.setAutoCommit(false);
            for (UUID tenant : new UUID[] {tenantA, tenantB}) {
                actAs(migrator, tenant);
                run(migrator, "INSERT INTO tenant (tenant_id, name) VALUES (?, 'T')", tenant);
                run(migrator, ADD_SITE, tenant, "Airport");
                migrator.commit();
            }
        }
        app = TestDatabase.connect("inspector_app");
        app.setAutoCommit(false);
    }

    @AfterEach
    void close() throws SQLException {
        app.close();
    }

    @Test
    void withoutATenantNothingIsVisible() throws SQLException {
        assertThat(count(app, "tenant")).isZero();
        assertThat(count(app, "site")).isZero();
        assertThatThrownBy(() -> run(app, ADD_SITE, tenantA, "New"))
                .hasMessageContaining("row-level security");
    }

    @Test
    void aTenantSeesOnlyItsOwnRows() throws SQLException {
        actAs(app, tenantA);

        assertThat(count(app, "tenant")).isEqualTo(1);
        assertThat(count(app, "site")).isEqualTo(1);
        assertThat(count(app, "site WHERE tenant_id = ?", tenantB)).isZero();
    }

    @Test
    void aTenantCannotChangeAnotherTenantsRows() throws SQLException {
        actAs(app, tenantA);

        assertThat(run(app, "UPDATE site SET name = 'x' WHERE tenant_id = ?", tenantB)).isZero();
        assertThatThrownBy(() -> run(app, ADD_SITE, tenantB, "New"))
                .hasMessageContaining("row-level security");
        app.rollback();

        actAs(app, tenantB);
        assertThat(count(app, "site WHERE name = 'Airport'")).isEqualTo(1);
    }

    @Test
    void theTenantEndsWithTheTransaction() throws SQLException {
        actAs(app, tenantA);
        assertThat(count(app, "site")).isEqualTo(1);
        app.commit();

        assertThat(count(app, "site")).isZero();
    }

    @Test
    void siteNamesAreUniqueOnlyWithinATenant() throws SQLException {
        // Both tenants already have an "Airport".
        actAs(app, tenantA);

        assertThatThrownBy(() -> run(app, ADD_SITE, tenantA, "AIRPORT"))
                .hasMessageContaining("site_name_key");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "ALTER TABLE site DISABLE ROW LEVEL SECURITY",
                "DROP POLICY tenant_only ON site",
                "CREATE TABLE inspector.other (id int)",
                "CREATE TABLE public.other (id int)",
                "TRUNCATE site",
                "SET ROLE inspector_migrator",
                "SELECT * FROM flyway_schema_history",
                "INSERT INTO tenant (tenant_id, name) VALUES (current_tenant(), 'x')",
                "UPDATE site SET tenant_id = tenant_id",
                "DELETE FROM site"
            })
    void theApiLoginCannotGetAroundTheRules(String attack) throws SQLException {
        actAs(app, tenantA);

        assertThatThrownBy(() -> run(app, attack))
                .isInstanceOf(SQLException.class)
                .extracting(e -> ((SQLException) e).getSQLState())
                .isEqualTo("42501"); // insufficient_privilege
    }

    @ParameterizedTest
    @ValueSource(strings = {"inspector_app", "inspector_migrator"})
    void noLoginHasSpecialRights(String login) throws SQLException {
        try (Connection connection = TestDatabase.connect(login)) {
            assertThat(
                            count(
                                    connection,
                                    "pg_roles WHERE rolname = current_user AND NOT (rolsuper OR"
                                            + " rolbypassrls OR rolcreaterole OR rolcreatedb)"))
                    .isEqualTo(1);
            assertThat(count(connection, "pg_auth_members WHERE member = current_user::regrole"))
                    .isZero();
        }
    }

    private static void actAs(Connection connection, UUID tenant) throws SQLException {
        run(connection, "SELECT set_config('app.tenant_id', ?, true)", tenant.toString());
    }

    private static int run(Connection connection, String sql, Object... values)
            throws SQLException {
        try (PreparedStatement statement = prepare(connection, sql, values)) {
            statement.execute();
            return statement.getUpdateCount();
        }
    }

    private static int count(Connection connection, String from, Object... values)
            throws SQLException {
        try (PreparedStatement statement =
                        prepare(connection, "SELECT count(*) FROM " + from, values);
                ResultSet rows = statement.executeQuery()) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object... values)
            throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
        return statement;
    }
}
