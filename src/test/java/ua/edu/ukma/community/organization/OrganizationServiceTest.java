package ua.edu.ukma.community.organization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.pagination.OffsetPage;
import static ua.edu.ukma.community.support.TestFixtures.FIXED_CLOCK;
import static ua.edu.ukma.community.support.TestFixtures.NOW;
import static ua.edu.ukma.community.support.TestFixtures.ORG_ID;
import static ua.edu.ukma.community.support.TestFixtures.OTHER_ORG_ID;
import static ua.edu.ukma.community.support.TestFixtures.archived;
import static ua.edu.ukma.community.support.TestFixtures.organization;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationService")
class OrganizationServiceTest {

    private static final UUID THIRD_ORG_ID = UUID.fromString("c0ffee00-1234-4abc-9def-56789abcdef0");

    @Mock
    private OrganizationRepository repository;
    @Mock
    private ApplicationEventPublisher publisher;

    private OrganizationService service;

    private Organization debate;
    private Organization coding;
    private Organization volunteers;

    @BeforeEach
    void setUp() {
        service = new OrganizationService(repository, publisher, FIXED_CLOCK);
        debate = organization(ORG_ID, "Дебатний клуб НаУКМА", "debate-club");
        coding = organization(OTHER_ORG_ID, "Клуб програмування", "coding-club");
        volunteers = organization(THIRD_ORG_ID, "Волонтерський рух", "volunteers");
    }

    @Nested
    @DisplayName("list")
    class ListOrganizations {

        @ParameterizedTest(name = "порожній запит [{0}] повертає всі організації за назвою")
        @NullAndEmptySource
        @ValueSource(strings = {"   "})
        void blankQueryReturnsAllSortedByName(String query) {
            when(repository.findAll()).thenReturn(List.of(debate, coding, volunteers));

            OffsetPage<Organization> page = service.list(query, 20, 0);

            assertThat(page.data()).extracting(Organization::name)
                    .containsExactly("Волонтерський рух", "Дебатний клуб НаУКМА", "Клуб програмування");
            assertThat(page.pagination().total()).isEqualTo(3);
        }

        @Test
        @DisplayName("пошук нечутливий до регістру й обрізає пробіли навколо запиту")
        void searchIsCaseInsensitiveAndTrimmed() {
            when(repository.findAll()).thenReturn(List.of(debate, coding, volunteers));

            OffsetPage<Organization> page = service.list("  КЛУБ ", 20, 0);

            assertThat(page.data()).containsExactly(debate, coding);
        }

        @Test
        @DisplayName("пошук знаходить організацію за slug")
        void searchMatchesSlug() {
            when(repository.findAll()).thenReturn(List.of(debate, coding, volunteers));

            assertThat(service.list("coding", 20, 0).data()).containsExactly(coding);
        }

        @Test
        @DisplayName("TC-010, FR-018: «дебати» знаходить «Дебатний клуб» (інша словоформа)")
        void searchIgnoresWordForms() {
            when(repository.findAll()).thenReturn(List.of(debate, coding, volunteers));

            assertThat(service.list("дебати", 20, 0).data()).containsExactly(debate);
        }

        @Test
        @DisplayName("FR-018: пошук іде й за описом, і за тегами")
        void searchMatchesDescriptionAndTags() {
            Organization helpers = new Organization(THIRD_ORG_ID, "Могилянська ініціатива", "initiative",
                    "Допомога ветеранам і переселенцям", List.of("волонтерство"), null, null, null, false, null,
                    NOW, NOW);
            when(repository.findAll()).thenReturn(List.of(debate, coding, helpers));

            assertThat(service.list("ветерани", 20, 0).data()).containsExactly(helpers);
            assertThat(service.list("волонтерство", 20, 0).data()).containsExactly(helpers);
        }

        @Test
        @DisplayName("FR-019: фільтр за тегом нечутливий до регістру й поєднується з пошуком")
        void filtersByTagCombinedWithSearch() {
            Organization taggedDebate = organization(ORG_ID, "Дебатний клуб НаУКМА", "debate-club",
                    List.of("дебати", "публічні виступи"));
            Organization taggedCoding = organization(OTHER_ORG_ID, "Клуб програмування", "coding-club",
                    List.of("it", "публічні виступи"));
            when(repository.findAll()).thenReturn(List.of(taggedDebate, taggedCoding, volunteers));

            assertThat(service.list(null, "  Публічні   Виступи ", false, 20, 0).data())
                    .containsExactly(taggedDebate, taggedCoding);
            assertThat(service.list("програмування", "публічні виступи", false, 20, 0).data())
                    .containsExactly(taggedCoding);
            assertThat(service.list(null, "шахи", false, 20, 0).data()).isEmpty();
        }

        @Test
        @DisplayName("FR-015: каталог не показує архівованих, archived=true — лише їх")
        void archivedAreSeparatedFromCatalog() {
            Organization archivedDebate = archived(debate);
            when(repository.findAll()).thenReturn(List.of(archivedDebate, coding, volunteers));

            assertThat(service.list(null, 20, 0).data()).containsExactly(volunteers, coding);
            assertThat(service.list("клуб", 20, 0).data()).containsExactly(coding);
            assertThat(service.list(null, null, true, 20, 0).data()).containsExactly(archivedDebate);
        }

        @Test
        @DisplayName("tags: теги активних організацій з кількістю, за абеткою")
        void tagSummariesSkipArchived() {
            Organization taggedDebate = organization(ORG_ID, "Дебатний клуб", "debate-club",
                    List.of("ігри", "яхти"));
            Organization taggedCoding = organization(OTHER_ORG_ID, "Клуб програмування", "coding-club",
                    List.of("ігри"));
            Organization archivedTagged = archived(organization(THIRD_ORG_ID, "Старий клуб", "old-club",
                    List.of("ігри", "архів")));
            when(repository.findAll()).thenReturn(List.of(taggedDebate, taggedCoding, archivedTagged));

            assertThat(service.tags()).containsExactly(new TagSummary("ігри", 2), new TagSummary("яхти", 1));
        }
    }

    @Test
    @DisplayName("get: неіснуюча організація → ORGANIZATION_NOT_FOUND")
    void getMissingThrowsNotFound() {
        UUID missing = UUID.randomUUID();
        when(repository.findById(missing)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(missing))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_NOT_FOUND))
                .hasMessageContaining(missing.toString());
    }

    @Nested
    @DisplayName("getBySlug")
    class GetBySlug {

        @Test
        @DisplayName("знаходить організацію за slug")
        void returnsOrganizationBySlug() {
            String missing = "debate-club";
            when(repository.findBySlug(missing)).thenReturn(Optional.of(debate));
            assertThat(service.getBySlug(missing)).isEqualTo(debate);
        }

        @Test
        @DisplayName("знаходить організацію за slug")
        void throwsNotFound() {
            String missing = "debate-club";
            when(repository.findBySlug(missing)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getBySlug(missing))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_NOT_FOUND))
                    .hasMessageContaining(missing);
        }
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("обрізає назву, вимикає автопублікацію, бере час із годинника")
        void createsWithDefaults() {
            when(repository.existsBySlug("fido", null)).thenReturn(false);
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Organization created = service.create(new OrganizationCreateRequest(
                    "  FIDo  ", "fido", "IT-спільнота", "fido_naukma", "fido@ukma.edu.ua", "head@ukma.edu.ua", null));

            assertThat(created.id()).isNotNull();
            assertThat(created.name()).isEqualTo("FIDo");
            assertThat(created.autoPublish()).isFalse();
            assertThat(created.createdAt()).isEqualTo(NOW);
            assertThat(created.updatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("зайнятий slug → SLUG_ALREADY_EXISTS і нічого не зберігається")
        void duplicateSlugIsRejected() {
            when(repository.existsBySlug("debate-club", null)).thenReturn(true);

            assertThatThrownBy(() -> service.create(new OrganizationCreateRequest(
                    "Ще один дебатний клуб", "debate-club", null, null, null, "head@ukma.edu.ua", null)))
                    .isInstanceOfSatisfying(ApiException.class, ex -> {
                        assertThat(ex.code()).isEqualTo(ErrorCode.SLUG_ALREADY_EXISTS);
                        assertThat(ex.details()).singleElement()
                                .satisfies(v -> assertThat(v.field()).isEqualTo("slug"));
                    });
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("FR-014: теги нормалізуються й зберігаються без дублікатів")
        void createsWithNormalizedTags() {
            when(repository.existsBySlug("fido", null)).thenReturn(false);
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Organization created = service.create(new OrganizationCreateRequest("FIDo", "fido", null, null, null,
                    "head@ukma.edu.ua", List.of(" IT ", "Хакатони", "it")));

            assertThat(created.tags()).containsExactly("it", "хакатони");
            assertThat(created.isArchived()).isFalse();
        }

        @Test
        @DisplayName("неприпустимий тег → VALIDATION_ERROR по полю tags, нічого не зберігається")
        void invalidTagIsRejected() {
            when(repository.existsBySlug("fido", null)).thenReturn(false);

            assertThatThrownBy(() -> service.create(new OrganizationCreateRequest("FIDo", "fido", null, null, null,
                    "head@ukma.edu.ua", List.of("#it"))))
                    .isInstanceOfSatisfying(ApiException.class, ex -> {
                        assertThat(ex.code()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                        assertThat(ex.details()).singleElement()
                                .satisfies(v -> assertThat(v.field()).isEqualTo("tags"));
                    });
            verify(repository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("змінює лише передані поля, createdAt не чіпає, slug не перевіряє")
        void partialUpdateKeepsOtherFields() {
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(debate));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Organization updated = service.update(ORG_ID,
                    new OrganizationUpdateRequest(null, null, "Новий опис", null, null, true, null));

            assertThat(updated.description()).isEqualTo("Новий опис");
            assertThat(updated.autoPublish()).isTrue();
            assertThat(updated).usingRecursiveComparison()
                    .ignoringFields("description", "autoPublish", "updatedAt")
                    .isEqualTo(debate);
            assertThat(updated.updatedAt()).isEqualTo(NOW);
            verify(repository, never()).existsBySlug(anyString(), any());
        }

        @Test
        @DisplayName("перевірка slug виключає саму організацію")
        void slugCheckExcludesOwnId() {
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(debate));
            when(repository.existsBySlug("debate-club", ORG_ID)).thenReturn(false);
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Organization updated = service.update(ORG_ID,
                    new OrganizationUpdateRequest(null, "debate-club", null, null, null, null, null));

            assertThat(updated.slug()).isEqualTo("debate-club");
            verify(repository).existsBySlug(eq("debate-club"), eq(ORG_ID));
            verify(repository, never()).existsBySlug(anyString(), isNull());
        }

        @Test
        @DisplayName("неіснуюча організація → ORGANIZATION_NOT_FOUND, без збереження")
        void updateMissingThrows() {
            UUID missing = UUID.randomUUID();
            when(repository.findById(missing)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(missing,
                    new OrganizationUpdateRequest("Назва", null, null, null, null, null, null)))
                    .isInstanceOf(ApiException.class);
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("FR-016: переданий список тегів повністю замінює старий, [] прибирає всі, null не чіпає")
        void tagsAreReplacedClearedOrKept() {
            Organization tagged = organization(ORG_ID, "Дебатний клуб", "debate-club", List.of("дебати"));
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(tagged));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            assertThat(service.update(ORG_ID, tagsOnly(List.of("Публічні виступи"))).tags())
                    .containsExactly("публічні виступи");
            assertThat(service.update(ORG_ID, tagsOnly(List.of())).tags()).isEmpty();
            assertThat(service.update(ORG_ID, tagsOnly(null)).tags()).containsExactly("дебати");
        }

        @Test
        @DisplayName("редагування архівованої організації не повертає її з архіву")
        void updateKeepsArchive() {
            Organization archivedDebate = archived(debate);
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(archivedDebate));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Organization updated = service.update(ORG_ID,
                    new OrganizationUpdateRequest(null, null, "Новий опис", null, null, null, null));

            assertThat(updated.archivedAt()).isEqualTo(archivedDebate.archivedAt());
        }

        private OrganizationUpdateRequest tagsOnly(List<String> tags) {
            return new OrganizationUpdateRequest(null, null, null, null, null, null, tags);
        }
    }

    @Nested
    @DisplayName("архівування (FR-015)")
    class Archive {

        @Test
        @DisplayName("archive ставить archivedAt = зараз, unarchive прибирає; решта полів не змінюється")
        void archiveAndUnarchive() {
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(debate));
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Organization archivedDebate = service.archive(ORG_ID);

            assertThat(archivedDebate.archivedAt()).isEqualTo(NOW);
            assertThat(archivedDebate.updatedAt()).isEqualTo(NOW);
            assertThat(archivedDebate).usingRecursiveComparison()
                    .ignoringFields("archivedAt", "updatedAt")
                    .isEqualTo(debate);

            when(repository.findById(ORG_ID)).thenReturn(Optional.of(archivedDebate));
            Organization restored = service.unarchive(ORG_ID);

            assertThat(restored.isArchived()).isFalse();
            assertThat(restored).usingRecursiveComparison().ignoringFields("updatedAt").isEqualTo(debate);
        }

        @Test
        @DisplayName("повторне архівування й повернення активної → INVALID_STATE_TRANSITION, без збереження")
        void repeatedTransitionsAreConflicts() {
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(archived(debate)));
            when(repository.findById(OTHER_ORG_ID)).thenReturn(Optional.of(coding));

            assertThatThrownBy(() -> service.archive(ORG_ID))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
            assertThatThrownBy(() -> service.unarchive(OTHER_ORG_ID))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("getForViewer: активну бачать усі, не питаючи хто; архівовану — лише ті, кому дозволено")
        void archivedProfileIsHiddenFromOthers() {
            when(repository.findById(OTHER_ORG_ID)).thenReturn(Optional.of(coding));
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(archived(debate)));

            assertThat(service.getForViewer(OTHER_ORG_ID, () -> {
                throw new AssertionError("для активної організації глядача не перевіряють");
            })).isEqualTo(coding);
            assertThat(service.getForViewer(ORG_ID, () -> true).isArchived()).isTrue();
            assertThatThrownBy(() -> service.getForViewer(ORG_ID, () -> false))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_NOT_FOUND));
        }

        @Test
        @DisplayName("requireActive: архівована → ORGANIZATION_ARCHIVED")
        void requireActiveRejectsArchived() {
            when(repository.findById(ORG_ID)).thenReturn(Optional.of(archived(debate)));
            when(repository.findById(OTHER_ORG_ID)).thenReturn(Optional.of(coding));

            assertThat(service.requireActive(OTHER_ORG_ID)).isEqualTo(coding);
            assertThatThrownBy(() -> service.requireActive(ORG_ID))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_ARCHIVED));
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("видаляє й публікує OrganizationDeleted для каскаду подій")
        void deletePublishesEvent() {
            when(repository.deleteById(ORG_ID)).thenReturn(true);

            service.delete(ORG_ID);

            ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
            verify(publisher).publishEvent(published.capture());
            assertThat(published.getValue()).isEqualTo(new OrganizationDeleted(ORG_ID));
        }

        @Test
        @DisplayName("неіснуюча організація → 404 і жодної події")
        void deleteMissingDoesNotPublish() {
            when(repository.deleteById(ORG_ID)).thenReturn(false);

            assertThatThrownBy(() -> service.delete(ORG_ID))
                    .isInstanceOfSatisfying(ApiException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.ORGANIZATION_NOT_FOUND));
            verifyNoInteractions(publisher);
        }
    }
}
