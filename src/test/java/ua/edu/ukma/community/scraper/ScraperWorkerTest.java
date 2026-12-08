package ua.edu.ukma.community.scraper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ua.edu.ukma.community.event.EventService;
import ua.edu.ukma.community.event.ScrapedEvent;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.edu.ukma.community.support.TestFixtures.FIXED_CLOCK;
import static ua.edu.ukma.community.support.TestFixtures.NOW;
import static ua.edu.ukma.community.support.TestFixtures.ORG_ID;
import static ua.edu.ukma.community.support.TestFixtures.SOURCE_ID;
import static ua.edu.ukma.community.support.TestFixtures.publishedEvent;

@ExtendWith(MockitoExtension.class)
@DisplayName("ScraperWorker: запуск збору (FR-023, NFR-007, FR-028)")
class ScraperWorkerTest {

    private static final UUID OTHER_SOURCE_ID = UUID.fromString("50000000-0000-4000-8000-000000000002");
    private static final ExtractedEvent TOURNAMENT = new ExtractedEvent("Дебатний турнір", NOW.plusDays(3),
            "ауд. 1-225", "Відкритий турнір");

    @Mock
    private SourceService sources;
    @Mock
    private EventService events;
    @Mock
    private PostFetcher fetcher;
    @Mock
    private EventExtractor extractor;

    private ScraperWorker worker;

    @BeforeEach
    void setUp() {
        worker = new ScraperWorker(sources, events, fetcher, extractor, FIXED_CLOCK, Duration.ZERO);
    }

    @Test
    @DisplayName("нові пости → події з місцем і посиланням; старіші за попередній запуск не йдуть у модель")
    void newPostsBecomeEvents() {
        InstagramPost fresh = post("1801", NOW.minusHours(2));
        InstagramPost old = post("1700", NOW.minusDays(3));
        when(sources.sourcesToCollect()).thenReturn(List.of(source(SOURCE_ID, "fido_naukma", NOW.minusDays(1),
                RunStatus.SUCCESS)));
        when(fetcher.recentPosts("fido_naukma")).thenReturn(List.of(fresh, old));
        when(extractor.extract(fresh)).thenReturn(Optional.of(TOURNAMENT));
        when(events.ingest(any())).thenReturn(Optional.of(publishedEvent(NOW.plusDays(3))));

        assertThat(worker.collectAll()).isEqualTo(1);

        ArgumentCaptor<ScrapedEvent> scraped = ArgumentCaptor.forClass(ScrapedEvent.class);
        verify(events).ingest(scraped.capture());
        assertThat(scraped.getValue()).isEqualTo(new ScrapedEvent(ORG_ID, SOURCE_ID, "1801", "Дебатний турнір",
                NOW.plusDays(3), "https://www.instagram.com/p/1801/", "ауд. 1-225", "Відкритий турнір"));
        verify(extractor, never()).extract(old);
        verify(sources).recordRun(SOURCE_ID, RunStatus.SUCCESS, null);
    }

    @Test
    @DisplayName("перший запуск дивиться на 14 днів назад, давніші пости пропускає")
    void firstRunLooksBack() {
        InstagramPost recent = post("1801", NOW.minusDays(10));
        InstagramPost ancient = post("1500", NOW.minusDays(20));
        when(sources.sourcesToCollect()).thenReturn(List.of(source(SOURCE_ID, "fido_naukma", null, null)));
        when(fetcher.recentPosts("fido_naukma")).thenReturn(List.of(recent, ancient));
        when(extractor.extract(recent)).thenReturn(Optional.empty());

        assertThat(worker.collectAll()).isZero();

        verify(extractor, never()).extract(ancient);
        verifyNoInteractions(events);
        verify(sources).recordRun(SOURCE_ID, RunStatus.SUCCESS, null);
    }

    @Test
    @DisplayName("NFR-007: тимчасовий збій Instagram повторюється 3 рази, потім FAILED з поясненням")
    void retriesThenFails() {
        when(sources.sourcesToCollect()).thenReturn(List.of(source(SOURCE_ID, "fido_naukma", null, null)));
        when(fetcher.recentPosts("fido_naukma"))
                .thenThrow(new ScraperException("Instagram тимчасово недоступний", true));

        assertThat(worker.collectAll()).isZero();

        verify(fetcher, times(ScraperWorker.ATTEMPTS)).recentPosts("fido_naukma");
        verify(sources).recordRun(SOURCE_ID, RunStatus.FAILED, "Instagram тимчасово недоступний");
    }

    @Test
    @DisplayName("NFR-007: зламане джерело не зупиняє інші; постійну помилку не повторюємо")
    void brokenSourceDoesNotStopOthers() {
        when(sources.sourcesToCollect()).thenReturn(List.of(
                source(SOURCE_ID, "personal.account", null, null),
                source(OTHER_SOURCE_ID, "fido_naukma", null, null)));
        when(fetcher.recentPosts("personal.account"))
                .thenThrow(new ScraperException("Instagram відхилив запит", false));
        when(fetcher.recentPosts("fido_naukma")).thenReturn(List.of());

        worker.collectAll();

        verify(fetcher, times(1)).recentPosts("personal.account");
        verify(sources).recordRun(SOURCE_ID, RunStatus.FAILED, "Instagram відхилив запит");
        verify(sources).recordRun(OTHER_SOURCE_ID, RunStatus.SUCCESS, null);
    }

    @Test
    @DisplayName("квота моделі вичерпалась → джерело FAILED, наступні пости чекають наступного запуску")
    void extractorFailureStopsSource() {
        InstagramPost first = post("1801", NOW.minusHours(1));
        InstagramPost second = post("1802", NOW.minusHours(2));
        when(sources.sourcesToCollect()).thenReturn(List.of(source(SOURCE_ID, "fido_naukma", null, null)));
        when(fetcher.recentPosts("fido_naukma")).thenReturn(List.of(first, second));
        when(extractor.extract(first)).thenThrow(new ScraperException("Gemini: вичерпано ліміт запитів", true));

        worker.collectAll();

        verify(extractor, never()).extract(second);
        verify(sources).recordRun(SOURCE_ID, RunStatus.FAILED, "Gemini: вичерпано ліміт запитів");
    }

    @Test
    @DisplayName("невалідна назва від моделі пропускає лише цей пост, джерело SUCCESS")
    void invalidEventSkipsOnlyThePost() {
        InstagramPost post = post("1801", NOW.minusHours(1));
        when(sources.sourcesToCollect()).thenReturn(List.of(source(SOURCE_ID, "fido_naukma", null, null)));
        when(fetcher.recentPosts("fido_naukma")).thenReturn(List.of(post));
        when(extractor.extract(post)).thenReturn(Optional.of(new ExtractedEvent("Ок", NOW.plusDays(1), null, null)));

        assertThat(worker.collectAll()).isZero();

        verifyNoInteractions(events);
        verify(sources).recordRun(SOURCE_ID, RunStatus.SUCCESS, null);
    }

    @Test
    @DisplayName("неочікувана помилка → FAILED без внутрішніх деталей для голови")
    void unexpectedErrorIsHidden() {
        InstagramPost post = post("1801", NOW.minusHours(1));
        when(sources.sourcesToCollect()).thenReturn(List.of(source(SOURCE_ID, "fido_naukma", null, null)));
        when(fetcher.recentPosts("fido_naukma")).thenReturn(List.of(post));
        when(extractor.extract(post)).thenReturn(Optional.of(TOURNAMENT));
        when(events.ingest(any())).thenThrow(new IllegalStateException("SQL: relation \"event\" is locked"));

        worker.collectAll();

        verify(sources).recordRun(SOURCE_ID, RunStatus.FAILED, "Внутрішня помилка під час збору");
    }

    private static ScraperSource source(UUID id, String handle, OffsetDateTime lastRunAt, RunStatus status) {
        OffsetDateTime created = NOW.minusDays(30);
        return new ScraperSource(id, ORG_ID, SourceType.INSTAGRAM, "https://www.instagram.com/" + handle + "/",
                true, lastRunAt, status, null, created, created);
    }

    private static InstagramPost post(String id, OffsetDateTime publishedAt) {
        return new InstagramPost(id, "Анонс " + id, publishedAt, "https://www.instagram.com/p/" + id + "/");
    }
}
