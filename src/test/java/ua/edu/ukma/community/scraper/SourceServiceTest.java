package ua.edu.ukma.community.scraper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.organization.InMemoryOrganizationRepository;
import ua.edu.ukma.community.organization.OrganizationDeleted;
import ua.edu.ukma.community.organization.OrganizationService;
import ua.edu.ukma.community.support.MutableClock;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static ua.edu.ukma.community.organization.InMemoryOrganizationRepository.CODING_CLUB_ID;
import static ua.edu.ukma.community.organization.InMemoryOrganizationRepository.DEBATE_CLUB_ID;

@DisplayName("SourceService: джерела подій (FR-021, FR-022, FR-028)")
class SourceServiceTest {

    private MutableClock clock;
    private InMemorySourceRepository repository;
    private OrganizationService organizations;
    private SourceService service;

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAtFixtureNow();
        repository = new InMemorySourceRepository();
        organizations = new OrganizationService(new InMemoryOrganizationRepository(clock), event -> {
        }, clock);
        service = new SourceService(repository, organizations, clock);
    }

    private ScraperSource add(UUID organizationId, String account) {
        return service.add(organizationId, new SourceCreateRequest(account, null));
    }

    private static ErrorCode codeOf(Throwable e) {
        return ((ApiException) e).code();
    }

    @Test
    @DisplayName("посилання на профіль → активне Instagram-джерело з канонічним URL, ще без запусків")
    void addsEnabledInstagramSource() {
        ScraperSource source = add(DEBATE_CLUB_ID, "https://www.instagram.com/UKMA.Debate/?igsh=abc");

        assertThat(source.type()).isEqualTo(SourceType.INSTAGRAM);
        assertThat(source.url()).isEqualTo("https://www.instagram.com/ukma.debate/");
        assertThat(source.username()).isEqualTo("ukma.debate");
        assertThat(source.enabled()).isTrue();
        assertThat(source.lastRunAt()).isNull();
        assertThat(source.lastRunStatus()).isNull();
        assertThat(service.list(DEBATE_CLUB_ID)).containsExactly(source);
    }

    @Test
    @DisplayName("TC-018: тип, крім INSTAGRAM, → VALIDATION_ERROR по полю type; INSTAGRAM у будь-якому регістрі — ок")
    void rejectsOtherTypes() {
        assertThatThrownBy(() -> service.add(DEBATE_CLUB_ID, new SourceCreateRequest("ukma.debate", "WHATSAPP")))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(e.details().getFirst().field()).isEqualTo("type");
                });
        assertThat(service.add(DEBATE_CLUB_ID, new SourceCreateRequest("ukma.debate", " instagram ")).type())
                .isEqualTo(SourceType.INSTAGRAM);
    }

    @Test
    @DisplayName("той самий акаунт удруге — SOURCE_ALREADY_EXISTS, навіть в іншій організації й іншим записом")
    void sameAccountOnlyOnce() {
        add(DEBATE_CLUB_ID, "ukma.debate");

        assertThatThrownBy(() -> add(DEBATE_CLUB_ID, "@UKMA.debate"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SOURCE_ALREADY_EXISTS));
        assertThatThrownBy(() -> add(CODING_CLUB_ID, "https://instagram.com/ukma.debate"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SOURCE_ALREADY_EXISTS));
    }

    @Test
    @DisplayName("FR-015: до архівованої організації джерело не підключити; невідома організація — 404")
    void archivedOrUnknownOrganization() {
        organizations.archive(DEBATE_CLUB_ID);

        assertThatThrownBy(() -> add(DEBATE_CLUB_ID, "ukma.debate"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.ORGANIZATION_ARCHIVED));
        assertThatThrownBy(() -> service.list(UUID.randomUUID()))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.ORGANIZATION_NOT_FOUND));
    }

    @Test
    @DisplayName("FR-022: вимкнення й увімкнення; повтор того самого стану нічого не змінює")
    void toggleEnabled() {
        ScraperSource source = add(DEBATE_CLUB_ID, "ukma.debate");
        clock.advance(Duration.ofMinutes(5));

        ScraperSource disabled = service.setEnabled(DEBATE_CLUB_ID, source.id(), false);
        ScraperSource again = service.setEnabled(DEBATE_CLUB_ID, source.id(), false);

        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.updatedAt()).isEqualTo(OffsetDateTime.now(clock));
        assertThat(again).isEqualTo(disabled);
        assertThat(service.setEnabled(DEBATE_CLUB_ID, source.id(), true).enabled()).isTrue();
    }

    @Test
    @DisplayName("TC-019: джерело чужої організації за її шляхом не знайти — 404, не змінюється й не видаляється")
    void foreignSourceIsNotFound() {
        ScraperSource debate = add(DEBATE_CLUB_ID, "ukma.debate");

        assertThatThrownBy(() -> service.setEnabled(CODING_CLUB_ID, debate.id(), false))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SOURCE_NOT_FOUND));
        assertThatThrownBy(() -> service.delete(CODING_CLUB_ID, debate.id()))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SOURCE_NOT_FOUND));
        assertThat(repository.findById(debate.id())).contains(debate);
    }

    @Test
    @DisplayName("FR-022: видалене джерело зникає; повторне видалення — 404")
    void delete() {
        ScraperSource source = add(DEBATE_CLUB_ID, "ukma.debate");

        service.delete(DEBATE_CLUB_ID, source.id());

        assertThat(service.list(DEBATE_CLUB_ID)).isEmpty();
        assertThatThrownBy(() -> service.delete(DEBATE_CLUB_ID, source.id()))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SOURCE_NOT_FOUND));
    }

    @Test
    @DisplayName("FR-023: воркер опитує лише увімкнені джерела неархівованих організацій")
    void sourcesToCollect() {
        ScraperSource debate = add(DEBATE_CLUB_ID, "ukma.debate");
        clock.advance(Duration.ofMinutes(1));
        ScraperSource coding = add(CODING_CLUB_ID, "ukma.coding");
        ScraperSource disabled = add(CODING_CLUB_ID, "ukma.coding.events");
        service.setEnabled(CODING_CLUB_ID, disabled.id(), false);

        // від найстарішого: порядок опитування не залежить від сховища
        assertThat(service.sourcesToCollect()).containsExactly(debate, coding);

        organizations.archive(DEBATE_CLUB_ID);

        assertThat(service.sourcesToCollect()).containsExactly(coding);
    }

    @Test
    @DisplayName("FR-028: запуск записує час і статус; помилка лише для FAILED і обрізається")
    void recordRun() {
        ScraperSource source = add(DEBATE_CLUB_ID, "ukma.debate");
        clock.advance(Duration.ofHours(1));

        service.recordRun(source.id(), RunStatus.FAILED, "x".repeat(SourceService.MAX_ERROR_LENGTH + 100));
        ScraperSource failed = repository.findById(source.id()).orElseThrow();

        assertThat(failed.lastRunAt()).isEqualTo(OffsetDateTime.now(clock));
        assertThat(failed.lastRunStatus()).isEqualTo(RunStatus.FAILED);
        assertThat(failed.lastError()).hasSize(SourceService.MAX_ERROR_LENGTH).endsWith("…");

        clock.advance(Duration.ofHours(1));
        service.recordRun(source.id(), RunStatus.SUCCESS, "ігнорується");
        ScraperSource succeeded = repository.findById(source.id()).orElseThrow();

        assertThat(succeeded.lastRunStatus()).isEqualTo(RunStatus.SUCCESS);
        assertThat(succeeded.lastError()).isNull();
        assertThat(succeeded.lastRunAt()).isEqualTo(OffsetDateTime.now(clock));
    }

    @Test
    @DisplayName("джерело, видалене посеред запуску, не воскресає від recordRun")
    void recordRunForDeletedSourceIsIgnored() {
        ScraperSource source = add(DEBATE_CLUB_ID, "ukma.debate");
        service.delete(DEBATE_CLUB_ID, source.id());

        service.recordRun(source.id(), RunStatus.SUCCESS, null);

        assertThat(repository.findById(source.id())).isEmpty();
    }

    @Test
    @DisplayName("видалення організації прибирає її джерела")
    void organizationDeletionRemovesSources() {
        add(DEBATE_CLUB_ID, "ukma.debate");
        ScraperSource coding = add(CODING_CLUB_ID, "ukma.coding");

        service.onOrganizationDeleted(new OrganizationDeleted(DEBATE_CLUB_ID));

        assertThat(repository.findEnabled()).containsExactly(coding);
    }
}
