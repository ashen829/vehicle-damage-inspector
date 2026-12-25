package com.vehicleinspector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** One pooled connection, so that every transaction reuses what the last one left behind. */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.maximum-pool-size=1",
            "spring.datasource.hikari.connection-timeout=2000"
        })
@Import(TestDatabase.class)
class TenantTransactionTests {

    private static final String TENANT = "SELECT current_tenant()";

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactions;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theTenantDoesNotStayOnTheConnection() {
        logIn(tenantA.toString());
        assertThat(tenantInTransaction()).isEqualTo(tenantA);
        assertThat(jdbc.queryForObject(TENANT, UUID.class)).isNull();

        logIn(tenantB.toString());
        assertThat(tenantInTransaction()).isEqualTo(tenantB);

        SecurityContextHolder.clearContext();
        assertThat(tenantInTransaction()).isNull();
    }

    @Test
    void aTenantLeftOnTheConnectionIsNotUsed() {
        jdbc.queryForObject(
                "SELECT set_config('app.tenant_id', ?, false)", String.class, tenantA.toString());
        try {
            assertThat(tenantInTransaction()).isNull();
        } finally {
            jdbc.queryForObject("SELECT set_config('app.tenant_id', '', false)", String.class);
        }
    }

    @Test
    void anotherKindOfLoginHasNoTenant() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new TestingAuthenticationToken(tenantA.toString(), "", "ROLE_reviewer"));

        assertThat(tenantInTransaction()).isNull();
    }

    @Test
    void readOnlyTransactionsHaveATenantToo() {
        logIn(tenantA.toString());
        TransactionTemplate readOnly = new TransactionTemplate(transactions);
        readOnly.setReadOnly(true);

        assertThat(readOnly.<UUID>execute(status -> jdbc.queryForObject(TENANT, UUID.class)))
                .isEqualTo(tenantA);
    }

    @Test
    void aFailureToSetTheTenantStopsTheTransactionAndFreesTheConnection() {
        // The login check refuses such a token. This is what happens if it ever did not.
        logIn("not a tenant");
        assertThatThrownBy(this::tenantInTransaction).isInstanceOf(IllegalStateException.class);
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();

        logIn(tenantA.toString());
        assertThat(tenantInTransaction()).isEqualTo(tenantA);
    }

    private UUID tenantInTransaction() {
        return new TransactionTemplate(transactions)
                .execute(status -> jdbc.queryForObject(TENANT, UUID.class));
    }

    private static void logIn(String tenant) {
        Jwt token =
                Jwt.withTokenValue("x").header("alg", "RS256").claim("tenant_id", tenant).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }
}
