package com.portfolio.baia.config;

import com.portfolio.baia.multitenancy.SchemaMultiTenantConnectionProvider;
import com.portfolio.baia.multitenancy.TenantIdentifierResolver;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Entrega ao Hibernate as INSTÂNCIAS (beans) do provider e do resolver. Configurar só o nome da
 * classe no application.yml faria o Hibernate tentar instanciá-las por reflexão, e o provider
 * precisa do DataSource no construtor.
 */
@Configuration
public class MultiTenancyConfig {

    @Bean
    HibernatePropertiesCustomizer multiTenancyCustomizer(SchemaMultiTenantConnectionProvider provider,
                                                         TenantIdentifierResolver resolver) {
        return properties -> {
            properties.put(AvailableSettings.MULTI_TENANT_CONNECTION_PROVIDER, provider);
            properties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);
        };
    }
}
