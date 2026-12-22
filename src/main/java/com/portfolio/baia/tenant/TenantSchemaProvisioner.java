package com.portfolio.baia.tenant;

import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** Cria/migra/remove o schema de um tenant. As migrations vêm de classpath:db/tenant. */
@Slf4j
@Component
public class TenantSchemaProvisioner {

    static final String TENANT_MIGRATIONS = "classpath:db/tenant";

    private final DataSource dataSource;

    public TenantSchemaProvisioner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Cria o schema (se não existir) e aplica as migrations pendentes. Idempotente. */
    public void migrate(String schema) {
        TenantSchemas.requireValidSchema(schema);
        Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)          // Flyway cria o schema se necessário e o usa como default
                .locations(TENANT_MIGRATIONS)
                .load()
                .migrate();
        log.debug("Tenant schema [{}] migrated", schema);
    }

    /** Usado para compensar falhas durante o cadastro de um tenant. */
    public void drop(String schema) {
        TenantSchemas.requireValidSchema(schema);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS \"" + schema + "\" CASCADE");
        } catch (SQLException e) {
            throw new IllegalStateException("Could not drop schema [" + schema + "]", e);
        }
    }
}
