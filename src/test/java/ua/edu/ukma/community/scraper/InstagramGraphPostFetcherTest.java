package ua.edu.ukma.community.scraper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Клієнт Instagram Graph API проти фальшивого HTTP-сервера: справжніх кредів для тесту не треба.
 */
@DisplayName("InstagramGraphPostFetcher: пости через Business Discovery (FR-023)")
class InstagramGraphPostFetcherTest {

    private static final String TOKEN = "ig-test-token";
    private static final String ENDPOINT = "https://graph.facebook.com/v26.0/17841400000000000?fields=";

    private static final String BODY = """
            {
              "business_discovery": {
                "media": {
                  "data": [
                    {
                      "id": "1801",
                      "caption": "Турнір у суботу о 18:00, ауд. 1-225",
                      "timestamp": "2026-10-21T10:00:00+0000",
                      "permalink": "https://www.instagram.com/p/AAA/"
                    },
                    {
                      "id": "1802",
                      "timestamp": "2026-10-20T08:30:00+0000",
                      "permalink": "https://www.instagram.com/p/BBB/"
                    },
                    {
                      "id": "1803",
                      "caption": "без посилання й часу"
                    }
                  ]
                },
                "id": "17841401441775531"
              },
              "id": "17841400000000000"
            }
            """;

    private MockRestServiceServer server;
    private InstagramGraphPostFetcher fetcher;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        fetcher = new InstagramGraphPostFetcher(builder, "v26.0", "17841400000000000", TOKEN);
    }

    @Test
    @DisplayName("повертає пости з підписом, часом і посиланням; неповні пропускає; токен лише в заголовку")
    void readsPosts() {
        server.expect(requestTo(allOf(startsWith(ENDPOINT), containsString("fido_naukma"),
                        not(containsString(TOKEN)))))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + TOKEN))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        List<InstagramPost> posts = fetcher.recentPosts("fido_naukma");

        assertThat(posts).containsExactly(
                new InstagramPost("1801", "Турнір у суботу о 18:00, ауд. 1-225",
                        OffsetDateTime.parse("2026-10-21T10:00:00Z"), "https://www.instagram.com/p/AAA/"),
                new InstagramPost("1802", "",
                        OffsetDateTime.parse("2026-10-20T08:30:00Z"), "https://www.instagram.com/p/BBB/"));
        server.verify();
    }

    @Test
    @DisplayName("Instagram відхилив запит (напр., особистий акаунт) → без повторів, з підказкою для голови")
    void clientErrorIsNotRetried() {
        server.expect(requestTo(startsWith(ENDPOINT)))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Invalid user id\",\"code\":110}}"));

        assertThatThrownBy(() -> fetcher.recentPosts("personal.account"))
                .isInstanceOfSatisfying(ScraperException.class, e -> {
                    assertThat(e.retryable()).isFalse();
                    assertThat(e.getMessage()).contains("Invalid user id").contains("професійний")
                            .doesNotContain(TOKEN);
                });
    }

    @Test
    @DisplayName("5xx → тимчасовий збій, варто повторити (NFR-007)")
    void serverErrorIsRetryable() {
        server.expect(requestTo(startsWith(ENDPOINT))).andRespond(withServerError());

        assertThatThrownBy(() -> fetcher.recentPosts("fido_naukma"))
                .isInstanceOfSatisfying(ScraperException.class, e -> assertThat(e.retryable()).isTrue());
    }

    @Test
    @DisplayName("тайм-аут → тимчасовий збій, у повідомленні немає URL і токена")
    void timeoutIsRetryable() {
        server.expect(requestTo(startsWith(ENDPOINT)))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> fetcher.recentPosts("fido_naukma"))
                .isInstanceOfSatisfying(ScraperException.class, e -> {
                    assertThat(e.retryable()).isTrue();
                    assertThat(e.getMessage()).doesNotContain("graph.facebook.com").doesNotContain(TOKEN);
                });
    }
}
