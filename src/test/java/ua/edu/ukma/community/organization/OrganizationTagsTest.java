package ua.edu.ukma.community.organization;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("OrganizationTags (FR-019)")
class OrganizationTagsTest {

    @Test
    @DisplayName("null — поле не передано, теги не змінюються")
    void nullMeansUnchanged() {
        assertThat(OrganizationTags.fromRequest(null)).isNull();
    }

    @Test
    @DisplayName("порожній список — прибрати всі теги")
    void emptyListClearsTags() {
        assertThat(OrganizationTags.fromRequest(List.of())).isEmpty();
    }

    @Test
    @DisplayName("регістр, пробіли й апострофи нормалізуються, дублікати відкидаються")
    void normalizesAndDeduplicates() {
        List<String> tags = OrganizationTags.fromRequest(List.of(
                "  Дебати ", "дебати", "ДЕБАТИ", "Публічні   виступи", "Ком’юніті", "комʼюніті"));

        assertThat(tags).containsExactly("дебати", "публічні виступи", "ком'юніті");
    }

    @ParameterizedTest(name = "«{0}» відхиляється")
    @ValueSource(strings = {"", "   ", "а", "#дебати", "c++", "кінець-", "-початок", "дуже-дуже-дуже-довгий-тег-понад"})
    void rejectsInvalidFormat(String tag) {
        List<String> raw = new ArrayList<>();
        raw.add(tag);

        assertThatThrownBy(() -> OrganizationTags.fromRequest(raw))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.code()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(ex.details()).singleElement()
                            .satisfies(v -> assertThat(v.field()).isEqualTo("tags"));
                });
    }

    @Test
    @DisplayName("null усередині списку відхиляється, а не падає")
    void nullElementIsRejected() {
        assertThatThrownBy(() -> OrganizationTags.fromRequest(Collections.singletonList(null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @ParameterizedTest(name = "«{0}» приймається")
    @ValueSource(strings = {"it", "е-спорт", "ком'юніті", "2026", "публічні виступи"})
    void acceptsValidTags(String tag) {
        assertThat(OrganizationTags.fromRequest(List.of(tag))).containsExactly(tag);
    }

    @Test
    @DisplayName("більше 10 різних тегів — VALIDATION_ERROR; повтори до ліміту не рахуються")
    void limitsDistinctTags() {
        List<String> eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> "тег" + i).toList();
        List<String> tenWithRepeats = new ArrayList<>(eleven.subList(0, 10));
        tenWithRepeats.add("ТЕГ1");

        assertThatThrownBy(() -> OrganizationTags.fromRequest(eleven))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThat(OrganizationTags.fromRequest(tenWithRepeats)).hasSize(10);
    }

    @Test
    @DisplayName("порядок — за українською абеткою: «і» перед «я», а не після, як у Unicode")
    void ukrainianAlphabeticalOrder() {
        Organization organization = new Organization(null, "Клуб", "club", null,
                List.of("яхти", "ігри", "єнот", "дебати"), null, null, null, false, null, null, null);

        assertThat(organization.tags()).containsExactly("дебати", "єнот", "ігри", "яхти");
    }
}
