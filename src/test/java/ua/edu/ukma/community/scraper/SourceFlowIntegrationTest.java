package ua.edu.ukma.community.scraper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ua.edu.ukma.community.auth.CodeSender;
import ua.edu.ukma.community.auth.TokenService;
import ua.edu.ukma.community.auth.User;
import ua.edu.ukma.community.auth.UserRepository;
import ua.edu.ukma.community.auth.UserStatus;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Джерела наскрізно через HTTP (профіль inmemory): права голови, повідомлення про помилки. Контекст спільний
 * з іншими наскрізними тестами, тож кожен тест створює власну організацію й унікальний акаунт.
 */
@SpringBootTest(properties = "auth.admin-emails=source-flow-admin@ukma.edu.ua")
@AutoConfigureMockMvc
@ActiveProfiles("inmemory")
@Tag("integration")
@DisplayName("Джерела наскрізно: голова підключає, вимикає й видаляє Instagram-джерело")
class SourceFlowIntegrationTest {

    /** Must match auth.admin-emails: CurrentUser syncs globalAdmin from the allow-list. */
    static final String ADMIN_EMAIL = "source-flow-admin@ukma.edu.ua";

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    UserRepository users;

    @Autowired
    TokenService tokens;

    @MockitoBean
    CodeSender codeSender;

    private String suffix;
    private User head;
    private String headToken;
    private String otherHeadToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        head = user("head", false);
        headToken = token(head);
        adminToken = token(adminUser());
        otherHeadToken = token(user("other", false));
    }

    private User adminUser() {
        OffsetDateTime now = OffsetDateTime.now();
        return users.findByEmail(ADMIN_EMAIL).orElseGet(() -> users.save(
                new User(UUID.randomUUID(), ADMIN_EMAIL, "hash", UserStatus.ACTIVE, true, null, now, now)));
    }

    private User user(String name, boolean globalAdmin) {
        OffsetDateTime now = OffsetDateTime.now();
        String email = name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@ukma.edu.ua";
        return users.save(new User(UUID.randomUUID(), email, "hash", UserStatus.ACTIVE, globalAdmin, null, now, now));
    }

    private String token(User user) {
        return tokens.issue(user).accessToken();
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, String token, String body)
            throws Exception {
        return perform(request.contentType(MediaType.APPLICATION_JSON).content(body), token);
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    /** Організація з першим головою {@link #head}; повертає шлях до її джерел. */
    private String sourcesOfNewOrganization() throws Exception {
        String organizationId = id(sendJson(post("/api/v1/organizations"), adminToken, """
                {"name":"Клуб %s","slug":"club-%s","headEmail":"%s"}""".formatted(suffix, suffix, head.email()))
                .andExpect(status().isCreated()));
        return "/api/v1/organizations/" + organizationId + "/sources";
    }

    @Test
    @DisplayName("FR-021, FR-022, FR-028: підключити посиланням → у списку зі станом запуску → вимкнути → видалити")
    void lifecycle() throws Exception {
        String sources = sourcesOfNewOrganization();
        String username = "club." + suffix;

        String sourceId = id(sendJson(post(sources), headToken,
                "{\"account\":\"https://www.instagram.com/%s/?igsh=xyz\"}".formatted(username))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString(sources + "/")))
                .andExpect(jsonPath("$.type").value("INSTAGRAM"))
                .andExpect(jsonPath("$.handle").value(username))
                .andExpect(jsonPath("$.url").value("https://www.instagram.com/" + username + "/"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.lastRunStatus").value(nullValue())));

        perform(get(sources), headToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(sourceId))
                .andExpect(jsonPath("$[0].lastRunAt").value(nullValue()));
        sendJson(patch(sources + "/" + sourceId), headToken, "{\"enabled\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        perform(delete(sources + "/" + sourceId), headToken).andExpect(status().isNoContent());
        perform(delete(sources + "/" + sourceId), headToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SOURCE_NOT_FOUND"));
    }

    @Test
    @DisplayName("TC-019: голова іншої організації, Global Admin без ролі голови й гість — без доступу")
    void onlyHeadsOfThisOrganization() throws Exception {
        String sources = sourcesOfNewOrganization();
        String sourceId = id(sendJson(post(sources), headToken, "{\"account\":\"club.%s\"}".formatted(suffix))
                .andExpect(status().isCreated()));

        perform(get(sources), otherHeadToken).andExpect(status().isForbidden());
        perform(get(sources), adminToken).andExpect(status().isForbidden());
        sendJson(patch(sources + "/" + sourceId), otherHeadToken, "{\"enabled\":false}")
                .andExpect(status().isForbidden());
        perform(delete(sources + "/" + sourceId), otherHeadToken).andExpect(status().isForbidden());
        mvc.perform(get(sources)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("TC-018: не Instagram чи посилання на допис — 400 з поясненням; повтор акаунта — 409")
    void rejectsWithExplanation() throws Exception {
        String sources = sourcesOfNewOrganization();

        sendJson(post(sources), headToken, "{\"account\":\"https://t.me/club_%s\"}".formatted(suffix))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("account"));
        sendJson(post(sources), headToken, "{\"account\":\"club.%s\",\"type\":\"WHATSAPP\"}".formatted(suffix))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("type"));
        sendJson(post(sources), headToken, "{\"account\":\"https://www.instagram.com/p/C1a2b3/\"}")
                .andExpect(status().isBadRequest());

        sendJson(post(sources), headToken, "{\"account\":\"club.%s\"}".formatted(suffix))
                .andExpect(status().isCreated());
        sendJson(post(sources), headToken, "{\"account\":\"@CLUB.%s\"}".formatted(suffix.toUpperCase(Locale.ROOT)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SOURCE_ALREADY_EXISTS"));
    }
}
