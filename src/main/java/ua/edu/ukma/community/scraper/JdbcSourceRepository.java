package ua.edu.ukma.community.scraper;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("!inmemory")
public class JdbcSourceRepository implements SourceRepository {

    private static final String COLUMNS = """
            id, organization_id, type, url, enabled, last_run_at, last_run_status, last_error, created_at, \
            updated_at""";
    private static final String SELECT = "SELECT " + COLUMNS + " FROM scraper_source ";

    private final JdbcClient jdbc;
    private final RowMapper<ScraperSource> mapper;

    public JdbcSourceRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        ZoneId zone = clock.getZone();
        this.mapper = (rs, rowNum) -> {
            String status = rs.getString("last_run_status");
            return new ScraperSource(
                    rs.getObject("id", UUID.class),
                    rs.getObject("organization_id", UUID.class),
                    SourceType.valueOf(rs.getString("type")),
                    rs.getString("url"),
                    rs.getBoolean("enabled"),
                    inZone(rs.getObject("last_run_at", OffsetDateTime.class), zone),
                    status == null ? null : RunStatus.valueOf(status),
                    rs.getString("last_error"),
                    inZone(rs.getObject("created_at", OffsetDateTime.class), zone),
                    inZone(rs.getObject("updated_at", OffsetDateTime.class), zone));
        };
    }

    @Override
    public Optional<ScraperSource> findById(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = ?")
                .param(id)
                .query(mapper)
                .optional();
    }

    @Override
    public List<ScraperSource> findByOrganizationId(UUID organizationId) {
        return jdbc.sql(SELECT + "WHERE organization_id = ?")
                .param(organizationId)
                .query(mapper)
                .list();
    }

    @Override
    public List<ScraperSource> findEnabled() {
        return jdbc.sql(SELECT + "WHERE enabled")
                .query(mapper)
                .list();
    }

    @Override
    public boolean existsByTypeAndUrl(SourceType type, String url) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM scraper_source WHERE type = ? AND url = ?)")
                .param(type.name())
                .param(url)
                .query(Boolean.class)
                .single();
    }

    @Override
    public ScraperSource save(ScraperSource s) {
        jdbc.sql("INSERT INTO scraper_source (" + COLUMNS + ") " + """
                        VALUES (:id, :organizationId, :type, :url, :enabled, :lastRunAt, :lastRunStatus, :lastError,
                                :createdAt, :updatedAt)
                        ON CONFLICT (id) DO UPDATE SET
                            enabled = EXCLUDED.enabled,
                            last_run_at = EXCLUDED.last_run_at,
                            last_run_status = EXCLUDED.last_run_status,
                            last_error = EXCLUDED.last_error,
                            updated_at = EXCLUDED.updated_at""")
                .param("id", s.id())
                .param("organizationId", s.organizationId())
                .param("type", s.type().name())
                .param("url", s.url())
                .param("enabled", s.enabled())
                .param("lastRunAt", s.lastRunAt())
                .param("lastRunStatus", s.lastRunStatus() == null ? null : s.lastRunStatus().name())
                .param("lastError", s.lastError())
                .param("createdAt", s.createdAt())
                .param("updatedAt", s.updatedAt())
                .update();
        return s;
    }

    @Override
    public boolean deleteById(UUID id) {
        // події з цього джерела лишаються: event.source_id стає NULL (ON DELETE SET NULL, FR-022)
        return jdbc.sql("DELETE FROM scraper_source WHERE id = ?")
                .param(id)
                .update() > 0;
    }

    @Override
    public void deleteByOrganizationId(UUID organizationId) {
        jdbc.sql("DELETE FROM scraper_source WHERE organization_id = ?")
                .param(organizationId)
                .update();
    }

    private static OffsetDateTime inZone(OffsetDateTime value, ZoneId zone) {
        return value == null ? null : value.atZoneSameInstant(zone).toOffsetDateTime();
    }
}
