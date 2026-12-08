package ua.edu.ukma.community.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.pagination.OffsetPage;
import ua.edu.ukma.community.organization.OrganizationDeleted;
import ua.edu.ukma.community.organization.OrganizationService;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.edu.ukma.community.support.TestFixtures.FIXED_CLOCK;
import static ua.edu.ukma.community.support.TestFixtures.NOW;
import static ua.edu.ukma.community.support.TestFixtures.ORG_ID;
import static ua.edu.ukma.community.support.TestFixtures.OTHER_ORG_ID;
import static ua.edu.ukma.community.support.TestFixtures.SOURCE_ID;
import static ua.edu.ukma.community.support.TestFixtures.archived;
import static ua.edu.ukma.community.support.TestFixtures.event;
import static ua.edu.ukma.community.support.TestFixtures.organization;
import static ua.edu.ukma.community.support.TestFixtures.publishedEvent;

@ExtendWith(MockitoExtension.class)
@DisplayName("EventService")
class EventServiceTest {

    @Mock
    private EventRepository repository;
    @Mock
    private OrganizationService organizations;
    @Mock
    private ApplicationEventPublisher publisher;

    private EventService service;

    @BeforeEach
    void setUp() {
        service = new EventService(repository, organizations, publisher, FIXED_CLOCK);
    }

    private static ApiException notFound(ErrorCode code) {
        return new ApiException(code, "не знайдено");
    }

    @Nested
    @DisplayName("digest")
    class Digest {

        @Test
        @DisplayName("сортує за часом початку те, що віддало сховище")
        void sortsWhatRepositoryReturned() {
            Event later = publishedEvent(NOW.plusDays(5));
            Event sooner = publishedEvent(NOW.plusHours(2));
            when(repository.findPublishedBetween(null, NOW, null)).thenReturn(List.of(later, sooner));

            OffsetPage<Event> page = service.digest(null, null, null, 20, 0);

            assertThat(page.data()).containsExactly(sooner, later);
            assertThat(page.pagination().total()).isEqualTo(2);
        }

        @Test
        @DisplayName("`from` у минулому підтягується до «зараз» перед запитом у сховище")
        void pastFromIsClampedToNow() {
            // відбір подій тепер у сховищі, тож перевіряємо саме межу, яку сервіс йому передає
            service.digest(null, NOW.minusDays(2), null, 20, 0);

            verify(repository).findPublishedBetween(null, NOW, null);
        }

        @Test
        @DisplayName("`from` у майбутньому передається як є")
        void futureFromIsPassedThrough() {
            OffsetDateTime from = NOW.plusDays(3);

            service.digest(null, from, null, 20, 0);

            verify(repository).findPublishedBetween(null, from, null);
        }

        @Test
        @DisplayName("організація і верхня межа передаються у сховище без змін")
        void organizationAndUpperBoundArePassedThrough() {
            OffsetDateTime to = NOW.plusDays(10);

            service.digest(OTHER_ORG_ID, null, to, 20, 0);

            verify(repository).findPublishedBetween(OTHER_ORG_ID, NOW, to);
        }

        @Test
        @DisplayName("from == to → INVALID_PARAMETER по полю `to`, сховище не викликається")
        void emptyRangeIsRejected() {
            assertThatThrownBy(() -> service.digest(null, NOW.plusDays(1), NOW.plusDays(1), 20, 0))
                    .isInstanceOfSatisfying(ApiException.class, ex -> {
                        assertThat(ex.code()).isEqualTo(ErrorCode.INVALID_PARAMETER);
                        assertThat(ex.details()).singleElement()
                                .satisfies(v -> assertThat(v.field()).isEqualTo("to"));
                    });
            verifyNoInteractions(repository);
        }

        @Test
        @DisplayName("TC-006, FR-015: події архівованої організації не потрапляють у дайджест")
        void hidesEventsOfArchivedOrganizations() {
            Event visible = publishedEvent(NOW.plusDays(1));
            Event archivedOrgEvent = event(OTHER_ORG_ID, EventStatus.PUBLISHED, true, NOW.plusDays(2));
            when(organizations.archivedIds()).thenReturn(Set.of(OTHER_ORG_ID));
            when(repository.findPublishedBetween(null, NOW, null)).thenReturn(List.of(archivedOrgEvent, visible));

            OffsetPage<Event> page = service.digest(null, null, null, 20, 0);

            assertThat(page.data()).containsExactly(visible);
            assertThat(page.pagination().total()).isEqualTo(1);
        }

        @Test
        @DisplayName("TC-005, FR-039: тег, організація й дати поєднуються; тег іде в сервіс організацій як є")
        void combinesTagWithOrganizationAndDates() {
            OffsetDateTime from = NOW.plusDays(1);
            OffsetDateTime to = NOW.plusDays(10);
            Event tagged = event(ORG_ID, EventStatus.PUBLISHED, true, NOW.plusDays(2));
            Event untagged = event(OTHER_ORG_ID, EventStatus.PUBLISHED, true, NOW.plusDays(3));
            when(organizations.idsWithTag("Дебати")).thenReturn(Set.of(ORG_ID));
            when(repository.findPublishedBetween(null, from, to)).thenReturn(List.of(untagged, tagged));

            assertThat(service.digest(null, "Дебати", from, to, 20, 0).data()).containsExactly(tagged);
        }
    }

    @Test
    @DisplayName("getPublished: опублікована подія архівованої організації для гостей не існує (404)")
    void getPublishedHidesArchivedOrganizationEvent() {
        Event published = publishedEvent(NOW.plusDays(1));
        when(repository.findById(published.id())).thenReturn(Optional.of(published));
        when(organizations.isArchived(ORG_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.getPublished(published.id()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.EVENT_NOT_FOUND));
    }

    @Test
    @DisplayName("getPublished: подія в черзі модерації для гостей не існує (404)")
    void getPublishedHidesPendingEvent() {
        Event pending = event(ORG_ID, EventStatus.PENDING, false, NOW.plusDays(1));
        when(repository.findById(pending.id())).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.getPublished(pending.id()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.EVENT_NOT_FOUND));
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("ручна подія публікується одразу, перевірена, без джерела скрейпера")
        void manualEventIsPublishedAndVerified() {
            when(organizations.requireActive(ORG_ID)).thenReturn(organization(ORG_ID, "Дебатний клуб", "debate-club"));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Event created = service.create(ORG_ID, new EventCreateRequest("  Турнір  ", null,
                    NOW.plusDays(3), "Корпус 1", null));

            assertThat(created.title()).isEqualTo("Турнір");
            assertThat(created.status()).isEqualTo(EventStatus.PUBLISHED);
            assertThat(created.verified()).isTrue();
            assertThat(created.isScraped()).isFalse();
            assertThat(created.createdAt()).isEqualTo(NOW);
            // R1: сервіс лише ставить розсилку в чергу, листи надсилає слухач у фоні
            verify(publisher).publishEvent(new EventPublished(created));
        }

        @Test
        @DisplayName("неіснуюча організація → помилка сервісу організацій, нічого не зберігається")
        void unknownOrganizationIsPropagated() {
            UUID missing = UUID.randomUUID();
            when(organizations.requireActive(missing)).thenThrow(notFound(ErrorCode.ORGANIZATION_NOT_FOUND));

            assertThatThrownBy(() -> service.create(missing,
                    new EventCreateRequest("Турнір", null, NOW.plusDays(3), null, null)))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_NOT_FOUND));
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("FR-015: в архівованій організації → ORGANIZATION_ARCHIVED, нічого не зберігається")
        void archivedOrganizationIsRejected() {
            when(organizations.requireActive(ORG_ID))
                    .thenThrow(new ApiException(ErrorCode.ORGANIZATION_ARCHIVED, "в архіві"));

            assertThatThrownBy(() -> service.create(ORG_ID,
                    new EventCreateRequest("Турнір", null, NOW.plusDays(3), null, null)))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_ARCHIVED));
            verify(repository, never()).save(any());
            verifyNoInteractions(publisher);
        }
    }

    @Nested
    @DisplayName("ingest (прийом від скрейпера)")
    class Ingest {

        private final ScrapedEvent scraped = new ScrapedEvent(ORG_ID, SOURCE_ID, "post-42",
                "  Вечір настільних ігор ", NOW.plusDays(2), "https://www.instagram.com/p/post-42/");

        @ParameterizedTest(name = "autoPublish={0} → {1}")
        @CsvSource({"true, PUBLISHED", "false, PENDING"})
        void statusDependsOnAutoPublish(boolean autoPublish, EventStatus expected) {
            when(repository.findBySourcePost(SOURCE_ID, "post-42")).thenReturn(Optional.empty());
            when(organizations.get(ORG_ID))
                    .thenReturn(organization(ORG_ID, "Дебатний клуб", "debate-club", autoPublish));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Optional<Event> ingested = service.ingest(scraped);

            assertThat(ingested).hasValueSatisfying(e -> {
                assertThat(e.status()).isEqualTo(expected);
                assertThat(e.verified()).isFalse();
                assertThat(e.title()).isEqualTo("Вечір настільних ігор");
                assertThat(e.isScraped()).isTrue();
            });
            if (expected == EventStatus.PUBLISHED) {
                verify(publisher).publishEvent(new EventPublished(ingested.orElseThrow()));
            } else {
                verify(publisher, never()).publishEvent(any(EventPublished.class));
            }
        }

        @Test
        @DisplayName("дублікат поста ігнорується: порожній результат, без збереження")
        void duplicatePostIsSkipped() {
            Event existing = event(ORG_ID, EventStatus.PUBLISHED, false, NOW.plusDays(2));
            when(repository.findBySourcePost(SOURCE_ID, "post-42")).thenReturn(Optional.of(existing));

            assertThat(service.ingest(scraped)).isEmpty();
            verifyNoInteractions(organizations);
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("FR-026: та сама подія з іншого джерела (назва без регістру й емодзі, ±15 хв) не дублюється")
        void sameEventFromAnotherSourceIsSkipped() {
            Event known = new Event(UUID.randomUUID(), ORG_ID, "🎲 ВЕЧІР НАСТІЛЬНИХ ІГОР!", null,
                    NOW.plusDays(2).plusMinutes(5).withOffsetSameInstant(ZoneOffset.UTC), null,
                    "https://www.instagram.com/p/other/", null, null, null, EventStatus.PUBLISHED, true, NOW, NOW);
            when(repository.findBySourcePost(SOURCE_ID, "post-42")).thenReturn(Optional.empty());
            when(organizations.get(ORG_ID))
                    .thenReturn(organization(ORG_ID, "Дебатний клуб", "debate-club", true));
            when(repository.findByOrganizationId(ORG_ID)).thenReturn(List.of(known));

            assertThat(service.ingest(scraped)).isEmpty();
            verify(repository, never()).save(any());
            verifyNoInteractions(publisher);
        }

        @Test
        @DisplayName("FR-024: місце й опис із поста потрапляють у подію")
        void keepsLocationAndDescription() {
            ScrapedEvent detailed = new ScrapedEvent(ORG_ID, SOURCE_ID, "post-43", "Лекція про ШІ", NOW.plusDays(3),
                    "https://www.instagram.com/p/post-43/", "  ауд. 1-225 ", "Відкрита лекція");
            when(repository.findBySourcePost(SOURCE_ID, "post-43")).thenReturn(Optional.empty());
            when(organizations.get(ORG_ID))
                    .thenReturn(organization(ORG_ID, "Дебатний клуб", "debate-club", false));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            assertThat(service.ingest(detailed)).hasValueSatisfying(e -> {
                assertThat(e.location()).isEqualTo("ауд. 1-225");
                assertThat(e.description()).isEqualTo("Відкрита лекція");
                assertThat(e.originalUrl()).isEqualTo("https://www.instagram.com/p/post-43/");
            });
        }

        @Test
        @DisplayName("FR-015: пост архівованої організації ігнорується, як і дублікат")
        void archivedOrganizationIsSkipped() {
            when(repository.findBySourcePost(SOURCE_ID, "post-42")).thenReturn(Optional.empty());
            when(organizations.get(ORG_ID))
                    .thenReturn(archived(organization(ORG_ID, "Дебатний клуб", "debate-club", true)));

            assertThat(service.ingest(scraped)).isEmpty();
            verify(repository, never()).save(any());
            verifyNoInteractions(publisher);
        }
    }

    @Nested
    @DisplayName("модерація")
    class Moderation {

        @Test
        @DisplayName("approve: PENDING → PUBLISHED, перевірена, updatedAt = зараз")
        void approvePendingSavesPublished() {
            Event pending = event(ORG_ID, EventStatus.PENDING, false, NOW.plusDays(1));
            when(repository.findById(pending.id())).thenReturn(Optional.of(pending));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Event approved = service.approve(pending.id());

            assertThat(approved.status()).isEqualTo(EventStatus.PUBLISHED);
            assertThat(approved.verified()).isTrue();
            assertThat(approved.updatedAt()).isEqualTo(NOW);
            verify(publisher).publishEvent(new EventPublished(approved));
        }

        @Test
        @DisplayName("FR-015: approve в архівованій організації → ORGANIZATION_ARCHIVED, без анонсу")
        void approveInArchivedOrganizationIsConflict() {
            Event pending = event(ORG_ID, EventStatus.PENDING, false, NOW.plusDays(1));
            when(repository.findById(pending.id())).thenReturn(Optional.of(pending));
            when(organizations.requireActive(ORG_ID))
                    .thenThrow(new ApiException(ErrorCode.ORGANIZATION_ARCHIVED, "в архіві"));

            assertThatThrownBy(() -> service.approve(pending.id()))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_ARCHIVED));
            verify(repository, never()).save(any());
            verifyNoInteractions(publisher);
        }

        @Test
        @DisplayName("reject опублікованої події → INVALID_STATE_TRANSITION, без збереження")
        void rejectPublishedIsConflict() {
            Event published = publishedEvent(NOW.plusDays(1));
            when(repository.findById(published.id())).thenReturn(Optional.of(published));

            assertThatThrownBy(() -> service.reject(published.id()))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("unpublish неіснуючої події → EVENT_NOT_FOUND")
        void unpublishMissingIsNotFound() {
            UUID missing = UUID.randomUUID();
            when(repository.findById(missing)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.unpublish(missing))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.EVENT_NOT_FOUND));
        }
    }

    @Test
    @DisplayName("видалення організації каскадно видаляє її події")
    void organizationDeletionCascades() {
        service.onOrganizationDeleted(new OrganizationDeleted(ORG_ID));

        verify(repository).deleteByOrganizationId(ORG_ID);
    }
}