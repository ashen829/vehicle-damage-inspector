package com.vehicleinspector.tenancy;

import javax.sql.DataSource;
import org.springframework.boot.transaction.autoconfigure.TransactionManagerCustomizers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionDefinition;

/**
 * Tells the database at the start of each transaction which tenant it serves. The tenant comes only
 * from the verified login token. Without one, row security hides every row.
 */
@Component("transactionManager")
class TenantTransactionManager extends JdbcTransactionManager {

    private static final long serialVersionUID = 1L;

    private final transient JdbcTemplate jdbc;

    TenantTransactionManager(DataSource dataSource, TransactionManagerCustomizers customizers) {
        super(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        customizers.customize(this);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        try {
            // "true" ends the setting with the transaction, so it never stays on the connection.
            // Without a tenant, this hides one that something else might have left there.
            jdbc.queryForObject(
                    "SELECT set_config('app.tenant_id', ?, true)", String.class, currentTenant());
        } catch (RuntimeException | Error e) {
            doCleanupAfterCompletion(transaction);
            throw e;
        }
    }

    private static String currentTenant() {
        if (SecurityContextHolder.getContext().getAuthentication()
                instanceof JwtAuthenticationToken login) {
            return TenantClaim.read(login.getToken())
                    .orElseThrow(() -> new IllegalStateException("Login without a tenant"))
                    .toString();
        }
        return "";
    }
}
