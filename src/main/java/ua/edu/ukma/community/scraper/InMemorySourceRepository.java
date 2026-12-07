package ua.edu.ukma.community.scraper;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
@Profile("inmemory")
public class InMemorySourceRepository implements SourceRepository {

    private final Map<UUID, ScraperSource> store = new ConcurrentHashMap<>();

    @Override
    public Optional<ScraperSource> findById(UUID id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<ScraperSource> findByOrganizationId(UUID organizationId) {
        return store.values().stream().filter(s -> s.organizationId().equals(organizationId)).toList();
    }

    @Override
    public List<ScraperSource> findEnabled() {
        return store.values().stream().filter(ScraperSource::enabled).toList();
    }

    @Override
    public boolean existsByTypeAndUrl(SourceType type, String url) {
        return store.values().stream().anyMatch(s -> s.type() == type && s.url().equals(url));
    }

    @Override
    public ScraperSource save(ScraperSource source) {
        store.put(source.id(), source);
        return source;
    }

    @Override
    public boolean deleteById(UUID id) {
        return store.remove(id) != null;
    }

    @Override
    public void deleteByOrganizationId(UUID organizationId) {
        store.values().removeIf(s -> s.organizationId().equals(organizationId));
    }
}
