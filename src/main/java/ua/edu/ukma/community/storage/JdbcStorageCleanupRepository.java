package ua.edu.ukma.community.storage;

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
public class JdbcStorageCleanupRepository implements StorageCleanupRepository {

    private static final String COLUMNS = """
            id, kind, target, status, attempts, next_attempt_at, last_error, created_at, updated_at""";

    private final JdbcClient jdbc;
    private final RowMapper<CleanupTask> mapper;

    public JdbcStorageCleanupRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        ZoneId zone = clock.getZone();
        this.mapper = (rs, rowNum) -> new CleanupTask(
                rs.getObject("id", UUID.class),
                CleanupTask.Kind.valueOf(rs.getString("kind")),
                rs.getString("target"),
                CleanupTask.Status.valueOf(rs.getString("status")),
                rs.getInt("attempts"),
                inZone(rs.getObject("next_attempt_at", OffsetDateTime.class), zone),
                rs.getString("last_error"),
                inZone(rs.getObject("created_at", OffsetDateTime.class), zone),
                inZone(rs.getObject("updated_at", OffsetDateTime.class), zone));
    }

    @Override
    public void enqueue(CleanupTask.Kind kind, String target, OffsetDateTime firstAttemptAt, OffsetDateTime now) {
        jdbc.sql("""
                        INSERT INTO storage_cleanup (id, kind, target, status, attempts, next_attempt_at,
                                                     created_at, updated_at)
                        VALUES (?, ?, ?, 'PENDING', 0, ?, ?, ?)
                        ON CONFLICT (kind, target) DO NOTHING""")
                .param(UUID.randomUUID())
                .param(kind.name())
                .param(target)
                .param(firstAttemptAt)
                .param(now)
                .param(now)
                .update();
    }

    /** Як і в черзі листів: {@code FOR UPDATE SKIP LOCKED} — одну задачу забирає рівно один воркер. */
    @Override
    public List<CleanupTask> claimDue(OffsetDateTime now, OffsetDateTime leaseUntil, int limit) {
        return jdbc.sql("UPDATE storage_cleanup SET " + """
                        attempts = attempts + 1, next_attempt_at = :leaseUntil, updated_at = :now
                        WHERE id IN (
                            SELECT id FROM storage_cleanup
                            WHERE status = 'PENDING' AND next_attempt_at <= :now
                            ORDER BY next_attempt_at
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED
                        )
                        RETURNING\s""" + COLUMNS)
                .param("now", now)
                .param("leaseUntil", leaseUntil)
                .param("limit", limit)
                .query(mapper)
                .list();
    }

    @Override
    public void update(CleanupTask t) {
        jdbc.sql("""
                        UPDATE storage_cleanup
                        SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ?, updated_at = ?
                        WHERE id = ?""")
                .param(t.status().name())
                .param(t.attempts())
                .param(t.nextAttemptAt())
                .param(t.lastError())
                .param(t.updatedAt())
                .param(t.id())
                .update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM storage_cleanup WHERE id = ?")
                .param(id)
                .update();
    }

    @Override
    public Optional<CleanupTask> find(CleanupTask.Kind kind, String target) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM storage_cleanup WHERE kind = ? AND target = ?")
                .param(kind.name())
                .param(target)
                .query(mapper)
                .optional();
    }

    private static OffsetDateTime inZone(OffsetDateTime value, ZoneId zone) {
        return value == null ? null : value.atZoneSameInstant(zone).toOffsetDateTime();
    }
}
