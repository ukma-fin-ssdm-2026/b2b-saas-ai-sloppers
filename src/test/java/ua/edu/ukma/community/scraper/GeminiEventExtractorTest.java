package ua.edu.ukma.community.scraper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.io.UncheckedIOException;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

/**
 * Розбір відповіді Gemini проти фальшивого HTTP-сервера. Справжня модель тут не викликається:
 * перевіряються запит, схема відповіді й наша валідація того, що модель повернула.
 */
@DisplayName("GeminiEventExtractor: розпізнавання анонсу в пості (FR-024)")
class GeminiEventExtractorTest {

    private static final String KEY = "gemini-test-key";
    private static final String URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-test:generateContent";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final OffsetDateTime PUBLISHED = OffsetDateTime.parse("2026-10-21T10:00:00Z");
    private static final InstagramPost POST = new InstagramPost("1801",
            "Дебатний турнір у суботу о 18:00, ауд. 1-225. Реєстрація в біо!", PUBLISHED,
            "https://www.instagram.com/p/AAA/");

    private MockRestServiceServer server;
    private GeminiEventExtractor extractor;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        extractor = new GeminiEventExtractor(builder, KEY, "gemini-test");
    }

    @Test
    @DisplayName("анонс → назва, час, місце й опис; запит з ключем у заголовку, JSON-схемою й текстом поста")
    void recognisesEvent() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", KEY))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.startsAt").exists())
                .andExpect(jsonPath("$.contents[0].parts[0].text", containsString("Дебатний турнір у суботу")))
                .andExpect(jsonPath("$.contents[0].parts[0].text", containsString("Wednesday, 21 October 2026")))
                .andRespond(answer("""
                        {"isEvent": true, "title": "Дебатний турнір", "startsAt": "2026-10-24T18:00:00+03:00",
                         "location": "ауд. 1-225", "description": "Відкритий турнір для всіх охочих"}
                        """));

        assertThat(extractor.extract(POST)).contains(new ExtractedEvent("Дебатний турнір",
                OffsetDateTime.parse("2026-10-24T18:00:00+03:00"), "ауд. 1-225", "Відкритий турнір для всіх охочих"));
        server.verify();
    }

    @Test
    @DisplayName("модель каже, що це не подія → порожньо")
    void notAnEvent() {
        server.expect(requestTo(URL)).andRespond(answer("""
                {"isEvent": false, "title": null, "startsAt": null, "location": null, "description": null}
                """));

        assertThat(extractor.extract(POST)).isEmpty();
    }

    @Test
    @DisplayName("подія без дати чи часу → порожньо: без часу подію не створюємо")
    void eventWithoutTimeIsSkipped() {
        server.expect(requestTo(URL)).andRespond(answer("""
                {"isEvent": true, "title": "Дебатний турнір", "startsAt": null, "location": null, "description": null}
                """));

        assertThat(extractor.extract(POST)).isEmpty();
    }

    @Test
    @DisplayName("час без зсуву вважається київським (24.10.2026 — ще літній час, +03:00)")
    void localTimeIsKyiv() {
        server.expect(requestTo(URL)).andRespond(answer("""
                {"isEvent": true, "title": "Дебатний турнір", "startsAt": "2026-10-24T18:00:00",
                 "location": null, "description": null}
                """));

        assertThat(extractor.extract(POST)).hasValueSatisfying(e ->
                assertThat(e.startsAt()).isEqualTo(OffsetDateTime.parse("2026-10-24T18:00:00+03:00")));
    }

    @Test
    @DisplayName("подія задовго до публікації — це звіт, а не анонс → порожньо")
    void pastEventIsSkipped() {
        server.expect(requestTo(URL)).andRespond(answer("""
                {"isEvent": true, "title": "Дебатний турнір", "startsAt": "2026-10-18T18:00:00+03:00",
                 "location": null, "description": null}
                """));

        assertThat(extractor.extract(POST)).isEmpty();
    }

    @Test
    @DisplayName("відповідь не JSON → пропускаємо пост, а не все джерело")
    void notJsonIsSkipped() {
        server.expect(requestTo(URL)).andRespond(answer("Вибачте, не можу допомогти"));

        assertThat(extractor.extract(POST)).isEmpty();
    }

    @Test
    @DisplayName("пост без підпису до моделі не йде")
    void blankCaptionIsNotSent() {
        InstagramPost photoOnly = new InstagramPost("1802", " ", PUBLISHED, "https://www.instagram.com/p/BBB/");

        assertThat(extractor.extract(photoOnly)).isEmpty();
        server.verify();
    }

    @Test
    @DisplayName("429 (вичерпано квоту) → тимчасовий збій, обробимо наступного запуску")
    void quotaIsRetryable() {
        server.expect(requestTo(URL)).andRespond(withTooManyRequests());

        assertThatThrownBy(() -> extractor.extract(POST))
                .isInstanceOfSatisfying(ScraperException.class, e -> assertThat(e.retryable()).isTrue());
    }

    @Test
    @DisplayName("400 (неправильний ключ чи модель) → не тимчасовий, ключа в повідомленні немає")
    void badRequestIsNotRetryable() {
        server.expect(requestTo(URL)).andRespond(withBadRequest());

        assertThatThrownBy(() -> extractor.extract(POST))
                .isInstanceOfSatisfying(ScraperException.class, e -> {
                    assertThat(e.retryable()).isFalse();
                    assertThat(e.getMessage()).doesNotContain(KEY);
                });
    }

    /** Відповідь Gemini: JSON моделі лежить рядком у {@code candidates[0].content.parts[0].text}. */
    private static ResponseCreator answer(String modelText) {
        try {
            String body = "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":"
                    + JSON.writeValueAsString(modelText) + "}]},\"finishReason\":\"STOP\"}]}";
            return withSuccess(body, MediaType.APPLICATION_JSON);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }
}
