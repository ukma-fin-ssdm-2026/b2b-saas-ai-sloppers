package ua.edu.ukma.community.subscription;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("!inmemory")
public class JdbcAnnouncementRepository implements AnnouncementRepository {

    private static final String COLUMNS = """
            id, event_id, email, status, attempts, next_attempt_at, last_error, created_at, updated_at""";

    private final JdbcClient jdbc;
    private final RowMapper<Announcement> mapper;

    public JdbcAnnouncementRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        ZoneId zone = clock.getZone();
        this.mapper = (rs, rowNum) -> new Announcement(
                rs.getObject("id", UUID.class),
                rs.getObject("event_id", UUID.class),
                rs.getString("email"),
                AnnouncementStatus.valueOf(rs.getString("status")),
                rs.getInt("attempts"),
                inZone(rs.getObject("next_attempt_at", OffsetDateTime.class), zone),
                rs.getString("last_error"),
                inZone(rs.getObject("created_at", OffsetDateTime.class), zone),
                inZone(rs.getObject("updated_at", OffsetDateTime.class), zone));
    }

    @Override
    public int enqueue(UUID eventId, Collection<String> emails, OffsetDateTime now) {
        int added = 0;
        for (String email : emails) {
            added += jdbc.sql("""
                            INSERT INTO announcement (id, event_id, email, status, attempts, next_attempt_at,
                                                      created_at, updated_at)
                            VALUES (?, ?, ?, 'PENDING', 0, ?, ?, ?)
                            ON CONFLICT (event_id, email) DO NOTHING""")
                    .param(UUID.randomUUID())
                    .param(eventId)
                    .param(email)
                    .param(now)
                    .param(now)
                    .param(now)
                    .update();
        }
        return added;
    }

    /**
     * Один запит: {@code FOR UPDATE SKIP LOCKED} не дає двом воркерам забрати той самий лист, а
     * {@code UPDATE ... RETURNING} одразу відкладає його й повертає вже зі збільшеним {@code attempts}.
     */
    @Override
    public List<Announcement> claimDue(OffsetDateTime now, OffsetDateTime leaseUntil, int limit) {
        return jdbc.sql("UPDATE announcement SET " + """
                        attempts = attempts + 1, next_attempt_at = :leaseUntil, updated_at = :now
                        WHERE id IN (
                            SELECT id FROM announcement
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
    public void update(Announcement a) {
        jdbc.sql("""
                        UPDATE announcement
                        SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ?, updated_at = ?
                        WHERE id = ?""")
                .param(a.status().name())
                .param(a.attempts())
                .param(a.nextAttemptAt())
                .param(a.lastError())
                .param(a.updatedAt())
                .param(a.id())
                .update();
    }

    @Override
    public Optional<Announcement> findByEventAndEmail(UUID eventId, String email) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM announcement WHERE event_id = ? AND email = ?")
                .param(eventId)
                .param(email)
                .query(mapper)
                .optional();
    }

    private static OffsetDateTime inZone(OffsetDateTime value, ZoneId zone) {
        return value == null ? null : value.atZoneSameInstant(zone).toOffsetDateTime();
    }
}
