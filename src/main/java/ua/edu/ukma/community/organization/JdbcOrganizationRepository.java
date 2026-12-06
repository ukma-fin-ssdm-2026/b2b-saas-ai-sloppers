package ua.edu.ukma.community.organization;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;


@Repository
@Profile("!inmemory")
public class JdbcOrganizationRepository implements OrganizationRepository {

    private static final String COLUMNS = """
            id, name, slug, description, instagram_handle, contact_email, logo_url, auto_publish, archived_at, \
            created_at, updated_at""";
    private static final String UPSERT = "INSERT INTO organization (" + COLUMNS + ") ";
    /** Теги збираються підзапитом: на каталог із десятків організацій це дешевше за окремий запит на кожну. */
    private static final String SELECT = """
            SELECT o.id, o.name, o.slug, o.description, o.instagram_handle, o.contact_email, o.logo_url,
                   o.auto_publish, o.archived_at, o.created_at, o.updated_at,
                   COALESCE((SELECT array_agg(t.name)
                             FROM organization_tag ot JOIN tag t ON t.id = ot.tag_id
                             WHERE ot.organization_id = o.id), '{}') AS tags
            FROM organization o
            """;

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final RowMapper<Organization> mapper;

    public JdbcOrganizationRepository(JdbcClient jdbc, PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
        ZoneId zone = clock.getZone();
        this.mapper = (rs, rowNum) -> new Organization(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("slug"),
                rs.getString("description"),
                tags(rs),
                rs.getString("instagram_handle"),
                rs.getString("contact_email"),
                rs.getString("logo_url"),
                rs.getBoolean("auto_publish"),
                inZone(rs.getObject("archived_at", OffsetDateTime.class), zone),
                inZone(rs.getObject("created_at", OffsetDateTime.class), zone),
                inZone(rs.getObject("updated_at", OffsetDateTime.class), zone));
    }

    @Override
    public Optional<Organization> findById(UUID id) {
        return jdbc.sql(SELECT + "WHERE o.id = ?")
                .param(id)
                .query(mapper)
                .optional();
    }

    @Override
    public Optional<Organization> findBySlug(String slug) {
        return jdbc.sql(SELECT + "WHERE o.slug = ?")
                .param(slug)
                .query(mapper)
                .optional();
    }

    @Override
    public List<Organization> findAll() {
        return jdbc.sql(SELECT)
                .query(mapper)
                .list();
    }

    @Override
    public Set<UUID> findArchivedIds() {
        return jdbc.sql("SELECT id FROM organization WHERE archived_at IS NOT NULL")
                .query(UUID.class)
                .set();
    }

    @Override
    public Set<UUID> findIdsByTag(String tag) {
        return jdbc.sql("""
                        SELECT ot.organization_id
                        FROM organization_tag ot JOIN tag t ON t.id = ot.tag_id
                        WHERE t.name = ?""")
                .param(tag)
                .query(UUID.class)
                .set();
    }

    @Override
    public boolean existsBySlug(String slug, UUID excludedId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM organization
                            WHERE slug = :slug AND (CAST(:excludedId AS uuid) IS NULL OR id <> :excludedId)
                        )""")
                .param("slug", slug)
                .param("excludedId", excludedId)
                .query(Boolean.class)
                .single();
    }

    /**
     * Організація й її теги — в одній транзакції: або змінюється все, або нічого. Якщо виклик уже
     * в транзакції (створення разом з першим головою), приєднується до неї.
     */
    @Override
    public Organization save(Organization o) {
        tx.executeWithoutResult(status -> {
            upsert(o);
            replaceTags(o.id(), o.tags());
        });
        return o;
    }

    @Override
    public boolean deleteById(UUID id) {
        // зв'язки з тегами видаляє ON DELETE CASCADE; сам тег лишається в словнику
        return jdbc.sql("DELETE FROM organization WHERE id = ?")
                .param(id)
                .update() > 0;
    }

    private void upsert(Organization o) {
        jdbc.sql(UPSERT + """
                        VALUES (:id, :name, :slug, :description, :instagramHandle, :contactEmail,
                                :logoUrl, :autoPublish, :archivedAt, :createdAt, :updatedAt)
                        ON CONFLICT (id) DO UPDATE SET
                            name = EXCLUDED.name,
                            slug = EXCLUDED.slug,
                            description = EXCLUDED.description,
                            instagram_handle = EXCLUDED.instagram_handle,
                            contact_email = EXCLUDED.contact_email,
                            logo_url = EXCLUDED.logo_url,
                            auto_publish = EXCLUDED.auto_publish,
                            archived_at = EXCLUDED.archived_at,
                            updated_at = EXCLUDED.updated_at""")
                .param("id", o.id())
                .param("name", o.name())
                .param("slug", o.slug())
                .param("description", o.description())
                .param("instagramHandle", o.instagramHandle())
                .param("contactEmail", o.contactEmail())
                .param("logoUrl", o.logoUrl())
                .param("autoPublish", o.autoPublish())
                .param("archivedAt", o.archivedAt())
                .param("createdAt", o.createdAt())
                .param("updatedAt", o.updatedAt())
                .update();
    }

    /**
     * Робить набір тегів організації рівним {@code tags}. Новий тег спершу потрапляє в словник
     * ({@code ON CONFLICT DO NOTHING}: дві організації можуть додати той самий новий тег одночасно),
     * потім зв'язується з організацією. Тегів не більше десяти, тож запит на кожен — прийнятно.
     */
    private void replaceTags(UUID organizationId, List<String> tags) {
        jdbc.sql("DELETE FROM organization_tag WHERE organization_id = ?")
                .param(organizationId)
                .update();
        for (String tag : tags) {
            jdbc.sql("INSERT INTO tag (id, name) VALUES (?, ?) ON CONFLICT (name) DO NOTHING")
                    .param(UUID.randomUUID())
                    .param(tag)
                    .update();
            jdbc.sql("""
                            INSERT INTO organization_tag (organization_id, tag_id)
                            SELECT ?, id FROM tag WHERE name = ?""")
                    .param(organizationId)
                    .param(tag)
                    .update();
        }
    }

    private static List<String> tags(ResultSet rs) throws SQLException {
        Array array = rs.getArray("tags");
        if (array == null) {
            return List.of();
        }
        try {
            return List.of((String[]) array.getArray());
        } finally {
            array.free();
        }
    }

    private static OffsetDateTime inZone(OffsetDateTime value, ZoneId zone) {
        return value == null ? null : value.atZoneSameInstant(zone).toOffsetDateTime();
    }
}
