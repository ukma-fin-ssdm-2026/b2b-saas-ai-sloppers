package ua.edu.ukma.community.organization;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OrganizationSearch (FR-018)")
class OrganizationSearchTest {

    private static final Organization DEBATE = new Organization(UUID.randomUUID(), "Дебатний клуб НаУКМА",
            "debate-club", "Щотижневі тренування з британського парламентського формату",
            List.of("публічні виступи"), null, null, null, false, null, null, null);

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "дебати, дебат",
            "клубу, клуб",
            "волонтерів, волонтер",
            "хакатонами, хакатон",
            "ветеранам, ветеран",
            // коротка основа не обрізається, латиниця не змінюється
            "клуб, клуб",
            "ігри, ігри",
            "debate, debate"
    })
    void stripsCommonUkrainianEndings(String word, String stem) {
        assertThat(OrganizationSearch.stem(word)).isEqualTo(stem);
    }

    @ParameterizedTest(name = "«{0}» знаходить дебатний клуб")
    @ValueSource(strings = {
            "дебати",                 // TC-010: інша словоформа
            "  ДЕБАТНИЙ ",             // регістр і пробіли
            "клубу дебатів",           // кілька слів у різних формах
            "парламентський формат",   // опис
            "виступ",                  // тег
            "debate-club",             // slug
            "наукма"
    })
    void matchesNameDescriptionTagsAndSlug(String query) {
        assertThat(OrganizationSearch.matching(query)).accepts(DEBATE);
    }

    @ParameterizedTest(name = "«{0}» не знаходить дебатний клуб")
    @ValueSource(strings = {"волонтери", "клуб програмування", "хакатон"})
    void everyWordMustMatch(String query) {
        assertThat(OrganizationSearch.matching(query)).rejects(DEBATE);
    }

    @ParameterizedTest(name = "порожній запит [{0}] підходить усім")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "!!!"})
    void blankQueryMatchesEverything(String query) {
        assertThat(OrganizationSearch.matching(query)).accepts(DEBATE);
    }

    @Test
    @DisplayName("організація без опису не ламає пошук")
    void organizationWithoutDescription() {
        Organization bare = new Organization(UUID.randomUUID(), "Шаховий клуб", "chess", null, List.of(),
                null, null, null, false, null, null, null);

        assertThat(OrganizationSearch.matching("шахи")).rejects(bare);
        assertThat(OrganizationSearch.matching("шаховий")).accepts(bare);
    }
}
