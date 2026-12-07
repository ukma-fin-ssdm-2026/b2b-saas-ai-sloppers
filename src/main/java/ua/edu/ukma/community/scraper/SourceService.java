package ua.edu.ukma.community.scraper;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.error.FieldViolation;
import ua.edu.ukma.community.organization.OrganizationDeleted;
import ua.edu.ukma.community.organization.OrganizationService;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Джерела подій організації (FR-021, FR-022, FR-028). Права голови перевіряє контролер; тут — правила
 * самих джерел. Для Scraper Worker — {@link #sourcesToCollect()} і {@link #recordRun}.
 */
@Service
public class SourceService {

    /** Скільки тексту помилки показувати голові: досить для «акаунт приватний», без стектрейсів. */
    static final int MAX_ERROR_LENGTH = 500;

    private static final Comparator<ScraperSource> OLDEST_FIRST =
            Comparator.comparing(ScraperSource::createdAt).thenComparing(ScraperSource::id);

    private final SourceRepository sources;
    private final OrganizationService organizations;
    private final Clock clock;

    public SourceService(SourceRepository sources, OrganizationService organizations, Clock clock) {
        this.sources = sources;
        this.organizations = organizations;
        this.clock = clock;
    }

    /** Джерела організації разом зі станом останнього запуску (FR-028), від найстарішого. */
    public List<ScraperSource> list(UUID organizationId) {
        organizations.get(organizationId);
        return sources.findByOrganizationId(organizationId).stream().sorted(OLDEST_FIRST).toList();
    }

    /**
     * Підключає Instagram-акаунт (FR-021): з username, @username чи посилання. Джерело одразу активне.
     *
     * @throws ApiException {@code VALIDATION_ERROR} — інший тип чи не Instagram-акаунт;
     *                      {@code SOURCE_ALREADY_EXISTS} — акаунт уже підключено;
     *                      {@code ORGANIZATION_ARCHIVED} — організація в архіві
     */
    public synchronized ScraperSource add(UUID organizationId, SourceCreateRequest request) {
        organizations.requireActive(organizationId);
        SourceType type = type(request.type());
        InstagramAccount account = InstagramAccount.parse(request.account());
        if (sources.existsByTypeAndUrl(type, account.profileUrl())) {
            throw new ApiException(ErrorCode.SOURCE_ALREADY_EXISTS, "Цей Instagram-акаунт уже підключено як джерело",
                    List.of(new FieldViolation(InstagramAccount.FIELD, "Акаунт уже підключено", request.account())));
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        return sources.save(new ScraperSource(UUID.randomUUID(), organizationId, type, account.profileUrl(), true,
                null, null, null, now, now));
    }

    /** Вмикає чи вимикає збір (FR-022); зібрані події лишаються. */
    public synchronized ScraperSource setEnabled(UUID organizationId, UUID sourceId, boolean enabled) {
        ScraperSource current = get(organizationId, sourceId);
        if (current.enabled() == enabled) {
            return current;
        }
        return sources.save(current.withEnabled(enabled, OffsetDateTime.now(clock)));
    }

    /** Видаляє джерело (FR-022); події з нього лишаються, але вже не прив'язані до джерела. */
    public synchronized void delete(UUID organizationId, UUID sourceId) {
        get(organizationId, sourceId);
        sources.deleteById(sourceId);
    }

    /** Що опитати на цьому запуску (FR-023): увімкнені джерела неархівованих організацій. */
    public List<ScraperSource> sourcesToCollect() {
        Set<UUID> archived = organizations.archivedIds();
        return sources.findEnabled().stream()
                .filter(s -> !archived.contains(s.organizationId()))
                .sorted(OLDEST_FIRST)
                .toList();
    }

    /**
     * Результат запуску збору для голови (FR-028). Скрейпер викликає це для кожного джерела окремо, тож
     * збій одного не впливає на запис про інші (NFR-007). Джерело, видалене посеред запуску, тихо пропускається.
     *
     * @param error коротко для голови, без стектрейсів і токенів; обрізається до {@value #MAX_ERROR_LENGTH}
     */
    public synchronized void recordRun(UUID sourceId, RunStatus status, String error) {
        sources.findById(sourceId).ifPresent(source ->
                sources.save(source.withRun(status, truncate(error), OffsetDateTime.now(clock))));
    }

    @EventListener
    public synchronized void onOrganizationDeleted(OrganizationDeleted deleted) {
        // у PostgreSQL це робить ON DELETE CASCADE; тут — для сховища в пам'яті
        sources.deleteByOrganizationId(deleted.organizationId());
    }

    /** Джерело лише з цієї організації: чуже — 404, а не 403, щоб не підтверджувати, що воно існує. */
    private ScraperSource get(UUID organizationId, UUID sourceId) {
        return sources.findById(sourceId)
                .filter(s -> s.organizationId().equals(organizationId))
                .orElseThrow(() -> new ApiException(ErrorCode.SOURCE_NOT_FOUND,
                        "Джерело " + sourceId + " не знайдено"));
    }

    private static SourceType type(String raw) {
        if (raw == null || raw.isBlank()) {
            return SourceType.INSTAGRAM;
        }
        try {
            return SourceType.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.validation("type", "Підтримується лише джерело типу INSTAGRAM (FR-067)", raw);
        }
    }

    private static String truncate(String error) {
        if (error == null || error.length() <= MAX_ERROR_LENGTH) {
            return error;
        }
        return error.substring(0, MAX_ERROR_LENGTH - 1) + "…";
    }
}
