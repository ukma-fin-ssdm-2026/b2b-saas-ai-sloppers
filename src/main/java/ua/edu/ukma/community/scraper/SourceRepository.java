package ua.edu.ukma.community.scraper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SourceRepository {

    Optional<ScraperSource> findById(UUID id);

    List<ScraperSource> findByOrganizationId(UUID organizationId);

    /** Джерела, які воркер має опитати (FR-023); архівованість організації перевіряє сервіс. */
    List<ScraperSource> findEnabled();

    boolean existsByTypeAndUrl(SourceType type, String url);

    ScraperSource save(ScraperSource source);

    boolean deleteById(UUID id);

    void deleteByOrganizationId(UUID organizationId);
}
