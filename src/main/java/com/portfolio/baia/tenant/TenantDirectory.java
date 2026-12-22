package com.portfolio.baia.tenant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Cache com TTL curto do lookup slug -> Tenant usado pelo TenantFilter (uma consulta por requisição
 * vira uma a cada TTL). Alterações feitas por esta instância invalidam a entrada na hora; outras
 * instâncias enxergam a mudança em, no máximo, o TTL. {@code app.tenants.cache-ttl=0s} desliga o cache.
 * Ausências (tenant inexistente) nunca são cacheadas.
 */
@Component
public class TenantDirectory {

    private record Entry(Tenant tenant, long loadedAtNanos) {
    }

    private final TenantRepository repository;
    private final long ttlNanos;
    private final ConcurrentMap<String, Entry> cache = new ConcurrentHashMap<>();

    public TenantDirectory(TenantRepository repository,
                           @Value("${app.tenants.cache-ttl:5s}") Duration ttl) {
        this.repository = repository;
        this.ttlNanos = ttl.toNanos();
    }

    public Optional<Tenant> findBySlug(String slug) {
        if (ttlNanos <= 0) {
            return repository.findBySlug(slug);
        }
        long now = System.nanoTime();
        Entry entry = cache.get(slug);
        if (entry != null && now - entry.loadedAtNanos() < ttlNanos) {
            return Optional.of(entry.tenant());
        }
        Optional<Tenant> loaded = repository.findBySlug(slug);
        if (loaded.isPresent()) {
            cache.put(slug, new Entry(loaded.get(), now));
        } else {
            cache.remove(slug);
        }
        return loaded;
    }

    public void invalidate(String slug) {
        cache.remove(slug);
    }
}
