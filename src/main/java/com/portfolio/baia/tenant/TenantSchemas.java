package com.portfolio.baia.tenant;

import java.util.regex.Pattern;

/** Regras de nomenclatura: slug (público) -> nome do schema PostgreSQL. */
public final class TenantSchemas {

    public static final String PREFIX = "tenant_";
    public static final String SLUG_REGEX = "^[a-z][a-z0-9_]{2,40}$";
    private static final Pattern SCHEMA_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    private TenantSchemas() {
    }

    public static String schemaFor(String slug) {
        return PREFIX + slug;
    }

    /** Defesa em profundidade: o nome vai para DDL, então só aceitamos [a-z0-9_]. */
    public static String requireValidSchema(String schema) {
        if (schema == null || !SCHEMA_PATTERN.matcher(schema).matches()) {
            throw new IllegalArgumentException("Invalid schema name: " + schema);
        }
        return schema;
    }
}
