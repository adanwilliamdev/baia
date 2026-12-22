package com.portfolio.baia.multitenancy;

import org.hibernate.engine.jdbc.connections.spi.MultiTenantConnectionProvider;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Pattern;

@Component
public class SchemaMultiTenantConnectionProvider implements MultiTenantConnectionProvider<String> {

    private static final Pattern VALID_SCHEMA_PATTERN = Pattern.compile("^[a-zA-Z0-9_]+$");
    private final DataSource dataSource;

    public SchemaMultiTenantConnectionProvider(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    private String sanitizeSchema(String tenantIdentifier) throws SQLException {
        if (tenantIdentifier == null || tenantIdentifier.isBlank()) {
            return "public";
        }
        if (!VALID_SCHEMA_PATTERN.matcher(tenantIdentifier).matches()) {
            throw new SQLException("Invalid tenant schema identifier: " + tenantIdentifier);
        }
        return tenantIdentifier;
    }

    @Override
    public Connection getAnyConnection() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void releaseAnyConnection(Connection connection) throws SQLException {
        connection.close();
    }

    @Override
    public Connection getConnection(String tenantIdentifier) throws SQLException {
        String schema = sanitizeSchema(tenantIdentifier);
        Connection connection = getAnyConnection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema + ", public");
        } catch (SQLException e) {
            connection.close();
            throw new SQLException("Could not alter JDBC connection to schema [" + schema + "]", e);
        }
        return connection;
    }

    @Override
    public void releaseConnection(String tenantIdentifier, Connection connection) throws SQLException {
        try (connection; Statement statement = connection.createStatement()) {
            statement.execute("SET search_path TO public");
        } catch (SQLException ignored) {
            // Connection will still be closed by try-with-resources
        }
    }

    @Override
    public boolean supportsAggressiveRelease() {
        return false;
    }

    @Override
    public boolean isUnwrappableAs(Class<?> unwrapType) {
        return false;
    }

    @Override
    public <T> T unwrap(Class<T> unwrapType) {
        return null;
    }
}