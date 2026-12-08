package ua.edu.ukma.community.event;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.pagination.OffsetPage;
import ua.edu.ukma.community.organization.Organization;
import ua.edu.ukma.community.organization.OrganizationDeleted;
import ua.edu.ukma.community.organization.OrganizationService;
import ua.edu.ukma.community.storage.ImageSwap;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;


@Service
public class EventService {

    private static final Comparator<Event> BY_START =
            Comparator.comparing(Event::startsAt).thenComparing(Event::id);

    private final EventRepository events;
    private final OrganizationService organizations;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public EventService(EventRepository events, OrganizationService organizations,
                        ApplicationEventPublisher publisher, Clock clock) {
        this.events = events;
        this.organizations = organizations;
        this.publisher = publisher;
        this.clock = clock;
    }


    public OffsetPage<Event> digest(UUID organizationId, OffsetDateTime from, OffsetDateTime to,
                                    int limit, int offset) {
        return digest(organizationId, null, from, to, limit, offset);
    }

    /**
     * Дайджест (FR-038) з фільтрами за організацією, тегом організації й діапазоном дат (FR-039);
     * фільтри поєднуються.
     *
     * @param tag лише події організацій з цим тегом; порожній або {@code null} — без фільтра
     */
    public OffsetPage<Event> digest(UUID organizationId, String tag, OffsetDateTime from, OffsetDateTime to,
                                    int limit, int offset) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw ApiException.invalidParameter("to", "Кінець діапазону має бути пізніше за початок", to.toString());
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime lowerBound = from != null && from.isAfter(now) ? from : now;
        // події архівованих організацій у каталог не потрапляють (FR-015, TC-006)
        Set<UUID> archived = organizations.archivedIds();
        Set<UUID> tagged = tag == null || tag.isBlank() ? null : organizations.idsWithTag(tag);
        List<Event> upcoming = events.findPublishedBetween(organizationId, lowerBound, to).stream()
                .filter(e -> !archived.contains(e.organizationId()))
                .filter(e -> tagged == null || tagged.contains(e.organizationId()))
                .sorted(BY_START)
                .toList();
        return OffsetPage.of(upcoming, limit, offset);
    }

    /** Подія для гостей і експорту в календар: неопублікована або з архівованої організації — 404. */
    public Event getPublished(UUID id) {
        return events.findById(id)
                .filter(Event::isPublished)
                .filter(e -> !organizations.isArchived(e.organizationId()))
                .orElseThrow(() -> notFound(id));
    }

    public Event get(UUID id) {
        return events.findById(id).orElseThrow(() -> notFound(id));
    }

    public OffsetPage<Event> listForOrganization(UUID organizationId, EventStatus status, Boolean verified,
                                                 int limit, int offset) {
        organizations.get(organizationId);
        List<Event> matching = events.findByOrganizationId(organizationId).stream()
                .filter(e -> status == null || e.status() == status)
                .filter(e -> verified == null || e.verified() == verified)
                .sorted(BY_START)
                .toList();
        return OffsetPage.of(matching, limit, offset);
    }

    public synchronized Event create(UUID organizationId, EventCreateRequest request) {
        organizations.requireActive(organizationId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Event created = events.save(new Event(UUID.randomUUID(), organizationId, request.title().trim(),
                request.description(), request.startsAt(), request.location(), request.originalUrl(),
                null, null, null, EventStatus.PUBLISHED, true, now, now));
        announce(created);
        return created;
    }

    public synchronized Event update(UUID id, EventUpdateRequest request) {
        return change(id, event -> event.withDetails(request.title(), request.description(),
                request.startsAt(), request.location(), request.originalUrl(), OffsetDateTime.now(clock)));
    }

    /** Замінює картинку й повертає попередній URL — під тим самим монітором, що й запис нової (R7). */
    public synchronized ImageSwap<Event> swapImage(UUID id, String imageUrl) {
        String previous = get(id).imageUrl();
        return new ImageSwap<>(change(id, event -> event.withImage(imageUrl, OffsetDateTime.now(clock))), previous);
    }

    /** Публікація в архівованій організації заборонена: інакше підписники отримали б анонс невидимої події. */
    public synchronized Event approve(UUID id) {
        Event before = get(id);
        organizations.requireActive(before.organizationId());
        Event after = change(id, event -> event.approve(OffsetDateTime.now(clock)));
        if (before.status() != EventStatus.PUBLISHED && after.isPublished()) {
            announce(after);
        }
        return after;
    }

    public synchronized Event reject(UUID id) {
        return change(id, event -> event.reject(OffsetDateTime.now(clock)));
    }

    public synchronized Event unpublish(UUID id) {
        return change(id, event -> event.unpublish(OffsetDateTime.now(clock)));
    }


    public synchronized Optional<Event> ingest(ScrapedEvent scraped) {
        if (events.findBySourcePost(scraped.sourceId(), scraped.externalPostId()).isPresent()) {
            return Optional.empty();
        }
        Organization organization = organizations.get(scraped.organizationId());
        if (organization.isArchived()) {
            // скрейпер ще міг зібрати пост до архівування: подію не створюємо, як і для дубліката
            return Optional.empty();
        }
        if (alreadyKnown(organization.id(), scraped)) {
            // FR-026: ту саму подію вже знайдено в іншому джерелі або голова створив її вручну
            return Optional.empty();
        }
        EventStatus status = organization.autoPublish() ? EventStatus.PUBLISHED : EventStatus.PENDING;
        OffsetDateTime now = OffsetDateTime.now(clock);
        Event saved = events.save(new Event(UUID.randomUUID(), organization.id(), scraped.title(),
                scraped.description(), scraped.startsAt(), scraped.location(), scraped.originalUrl(), null,
                scraped.sourceId(), scraped.externalPostId(), status, false, now, now));
        if (saved.isPublished()) {
            announce(saved);
        }
        return Optional.of(saved);
    }

    @EventListener
    public synchronized void onOrganizationDeleted(OrganizationDeleted deleted) {
        events.deleteByOrganizationId(deleted.organizationId());
    }

    /**
     * Лише ставить розсилку в чергу (R1): листи надсилає слухач {@link EventPublished}
     * після коміту в окремому обмеженому пулі. Раніше SMTP викликався тут, під {@code synchronized},
     * і повільний поштовий сервер блокував створення й модерацію подій для всіх.
     */
    private void announce(Event published) {
        publisher.publishEvent(new EventPublished(published));
    }

    /** Подія організації з тією самою назвою (без регістру й емодзі) і часом у межах 15 хвилин (FR-026). */
    private boolean alreadyKnown(UUID organizationId, ScrapedEvent scraped) {
        String key = DedupKey.of(scraped.title(), scraped.startsAt());
        return events.findByOrganizationId(organizationId).stream()
                .anyMatch(existing -> key.equals(DedupKey.of(existing.title(), existing.startsAt())));
    }

    private Event change(UUID id, UnaryOperator<Event> transition) {
        return events.save(transition.apply(get(id)));
    }

    private static ApiException notFound(UUID id) {
        return new ApiException(ErrorCode.EVENT_NOT_FOUND, "Подію " + id + " не знайдено");
    }
}
