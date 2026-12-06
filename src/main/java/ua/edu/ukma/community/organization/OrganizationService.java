package ua.edu.ukma.community.organization;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.error.FieldViolation;
import ua.edu.ukma.community.common.pagination.OffsetPage;
import ua.edu.ukma.community.storage.ImageSwap;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
public class OrganizationService {

    private static final Comparator<Organization> BY_NAME =
            Comparator.comparing(Organization::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Organization::id);

    private final OrganizationRepository organizations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public OrganizationService(OrganizationRepository organizations, ApplicationEventPublisher events, Clock clock) {
        this.organizations = organizations;
        this.events = events;
        this.clock = clock;
    }

    /** Публічний каталог: лише активні організації (FR-017). */
    public OffsetPage<Organization> list(String query, int limit, int offset) {
        return list(query, null, false, limit, offset);
    }

    /**
     * Каталог з пошуком (FR-018) і фільтром за тегом (FR-019); фільтри поєднуються.
     *
     * @param tag      лише організації з цим тегом; порівнюється після тієї самої нормалізації, що й при збереженні
     * @param archived {@code false} — активні (каталог), {@code true} — лише архівовані (для Global Admin)
     */
    public OffsetPage<Organization> list(String query, String tag, boolean archived, int limit, int offset) {
        String wantedTag = tag == null || tag.isBlank() ? null : OrganizationTags.normalize(tag);
        List<Organization> matching = organizations.findAll().stream()
                .filter(o -> o.isArchived() == archived)
                .filter(o -> wantedTag == null || o.tags().contains(wantedTag))
                .filter(OrganizationSearch.matching(query))
                .sorted(BY_NAME)
                .toList();
        return OffsetPage.of(matching, limit, offset);
    }

    /** Теги активних організацій з кількістю, за абеткою: варіанти для фільтра каталогу. */
    public List<TagSummary> tags() {
        Map<String, Long> counts = organizations.findAll().stream()
                .filter(o -> !o.isArchived())
                .flatMap(o -> o.tags().stream())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(OrganizationTags.ORDER))
                .map(e -> new TagSummary(e.getKey(), e.getValue()))
                .toList();
    }

    /** Будь-яка організація, зокрема архівована: для внутрішніх перевірок і дій голови чи адміна. */
    public Organization get(UUID id) {
        return organizations.findById(id).orElseThrow(() -> notFound(id.toString()));
    }

    /**
     * Профіль для перегляду: архівована організація існує лише для тих, кому дозволено її бачити,
     * для решти — {@code 404}, як і в каталозі (FR-015).
     *
     * @param mayViewArchived викликається лише для архівованої організації, тож для активної
     *                        не треба з'ясовувати, хто дивиться
     */
    public Organization getForViewer(UUID id, BooleanSupplier mayViewArchived) {
        Organization organization = get(id);
        if (organization.isArchived() && !mayViewArchived.getAsBoolean()) {
            throw notFound(id.toString());
        }
        return organization;
    }

    public Organization getBySlug(String slug) {
        String normalized = normalizeSlug(slug);
        return organizations.findBySlug(normalized).orElseThrow(() -> notFound(normalized));
    }

    public boolean exists(UUID id) {
        return organizations.findById(id).isPresent();
    }

    /**
     * Організація для дії, недоступної в архіві: нова подія, публікація, підписка.
     *
     * @throws ApiException {@code ORGANIZATION_NOT_FOUND} або {@code ORGANIZATION_ARCHIVED}
     */
    public Organization requireActive(UUID id) {
        Organization organization = get(id);
        if (organization.isArchived()) {
            throw archived(id);
        }
        return organization;
    }

    public boolean isArchived(UUID id) {
        return get(id).isArchived();
    }

    public Set<UUID> archivedIds() {
        return organizations.findArchivedIds();
    }

    /** Організації з тегом (FR-019, FR-039); тег нормалізується так само, як при збереженні. */
    public Set<UUID> idsWithTag(String tag) {
        return organizations.findIdsByTag(OrganizationTags.normalize(tag));
    }

    public synchronized Organization create(OrganizationCreateRequest request) {
        ensureSlugFree(request.slug(), null);
        List<String> tags = OrganizationTags.fromRequest(request.tags());
        OffsetDateTime now = OffsetDateTime.now(clock);
        return organizations.save(new Organization(UUID.randomUUID(), request.name().trim(), request.slug(),
                request.description(), tags, request.instagramHandle(), request.contactEmail(), null, false, null,
                now, now));
    }

    public synchronized Organization update(UUID id, OrganizationUpdateRequest request) {
        Organization current = get(id);
        if (request.slug() != null) {
            ensureSlugFree(request.slug(), id);
        }
        List<String> tags = OrganizationTags.fromRequest(request.tags());
        return organizations.save(new Organization(current.id(),
                request.name() != null ? request.name().trim() : current.name(),
                request.slug() != null ? request.slug() : current.slug(),
                request.description() != null ? request.description() : current.description(),
                tags != null ? tags : current.tags(),
                request.instagramHandle() != null ? request.instagramHandle() : current.instagramHandle(),
                request.contactEmail() != null ? request.contactEmail() : current.contactEmail(),
                current.logoUrl(),
                request.autoPublish() != null ? request.autoPublish() : current.autoPublish(),
                current.archivedAt(),
                current.createdAt(), OffsetDateTime.now(clock)));
    }

    /** Замінює логотип і повертає попередній URL — під тим самим монітором, що й запис нового (R7). */
    public synchronized ImageSwap<Organization> swapLogo(UUID id, String logoUrl) {
        Organization current = get(id);
        Organization updated = organizations.save(current.withLogo(logoUrl, OffsetDateTime.now(clock)));
        return new ImageSwap<>(updated, current.logoUrl());
    }

    /**
     * Архівує організацію (FR-015): вона зникає з каталогу, а її події — з дайджесту. Нічого не видаляється,
     * тож {@link #unarchive(UUID)} повертає все як було.
     */
    public synchronized Organization archive(UUID id) {
        Organization current = get(id);
        if (current.isArchived()) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION, "Організацію " + id + " уже архівовано");
        }
        return organizations.save(current.archived(OffsetDateTime.now(clock)));
    }

    public synchronized Organization unarchive(UUID id) {
        Organization current = get(id);
        if (!current.isArchived()) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION, "Організація " + id + " не в архіві");
        }
        return organizations.save(current.restored(OffsetDateTime.now(clock)));
    }

    public synchronized void delete(UUID id) {
        if (!organizations.deleteById(id)) {
            throw notFound(id.toString());
        }
        events.publishEvent(new OrganizationDeleted(id));
    }

    private void ensureSlugFree(String slug, UUID exceptId) {
        if (organizations.existsBySlug(slug, exceptId)) {
            throw new ApiException(ErrorCode.SLUG_ALREADY_EXISTS, "Організація з таким slug уже існує",
                    List.of(new FieldViolation("slug", "Slug зайнятий", slug)));
        }
    }

    private static String normalizeSlug(String slug) {
        return slug.trim().toLowerCase(Locale.ROOT);
    }

    private static ApiException notFound(String key) {
        return new ApiException(ErrorCode.ORGANIZATION_NOT_FOUND, "Організацію " + key + " не знайдено");
    }

    private static ApiException archived(UUID id) {
        return new ApiException(ErrorCode.ORGANIZATION_ARCHIVED, "Організація " + id + " в архіві");
    }
}
