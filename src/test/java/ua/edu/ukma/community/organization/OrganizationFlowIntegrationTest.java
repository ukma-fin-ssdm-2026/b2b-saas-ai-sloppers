package ua.edu.ukma.community.organization;

import com.fasterxml.jackson.databind.JsonNode;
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

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Теги й архівування організацій наскрізно через HTTP (профіль inmemory): Spring Security, JWT,
 * справжні контролери. Контекст спільний з іншими наскрізними тестами, тож кожен тест створює власних
 * користувачів і організацію з унікальним slug і тегом.
 */
@SpringBootTest(properties = "auth.admin-emails=org-flow-admin@ukma.edu.ua")
@AutoConfigureMockMvc
@ActiveProfiles("inmemory")
@Tag("integration")
@DisplayName("Організації наскрізно: теги (FR-019), пошук (FR-018), архівування (FR-015)")
class OrganizationFlowIntegrationTest {

    static final String ORGANIZATIONS = "/api/v1/organizations";
    static final String EVENTS = "/api/v1/events";
    /** Must match auth.admin-emails: CurrentUser syncs globalAdmin from the allow-list. */
    static final String ADMIN_EMAIL = "org-flow-admin@ukma.edu.ua";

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
    private String adminToken;
    private String headToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        head = user("head", false);
        adminToken = token(adminUser());
        headToken = token(head);
        userToken = token(user("alice", false));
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
        JsonNode body = json.readTree(result.andReturn().getResponse().getContentAsString());
        return body.get("id").asText();
    }

    /** Організація з першим головою {@link #head} і тегами; повертає шлях до неї. */
    private String createOrganization(String tagsJson) throws Exception {
        return ORGANIZATIONS + "/" + id(sendJson(post(ORGANIZATIONS), adminToken, """
                {"name":"Клуб %s","slug":"club-%s","description":"Дебати щочетверга",\
                "headEmail":"%s","tags":%s}""".formatted(suffix, suffix, head.email(), tagsJson))
                .andExpect(status().isCreated()));
    }

    @Test
    @DisplayName("FR-014, FR-016, FR-019: теги нормалізуються, фільтр і список тегів бачить гість")
    void tagsAndFilter() throws Exception {
        String tag = "тег" + suffix;
        String path = createOrganization("[\"  ТЕГ%s \", \"Дебати\", \"дебати\"]".formatted(suffix));

        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags", contains("дебати", tag)))
                .andExpect(jsonPath("$.archivedAt").value(nullValue()));
        mvc.perform(get(ORGANIZATIONS).param("tag", tag.toUpperCase(Locale.ROOT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagination.total").value(1))
                .andExpect(jsonPath("$.data[0].slug").value("club-" + suffix));
        mvc.perform(get(ORGANIZATIONS + "/tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == '%s')].organizations".formatted(tag), contains(1)));

        sendJson(patch(path), headToken, "{\"tags\":[\"риторика\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags", contains("риторика")));
        mvc.perform(get(ORGANIZATIONS).param("tag", tag))
                .andExpect(jsonPath("$.pagination.total").value(0));
        mvc.perform(get(ORGANIZATIONS + "/tags"))
                .andExpect(jsonPath("$[*].name", not(hasItem(tag))));
    }

    @Test
    @DisplayName("TC-005, FR-039: дайджест подій фільтрується за тегом організації")
    void eventsFilteredByOrganizationTag() throws Exception {
        String tag = "тег" + suffix;
        String path = createOrganization("[\"%s\"]".formatted(tag));
        String eventId = id(sendJson(post(path + "/events"), headToken, """
                {"title":"Відкрита гра","startsAt":"%s"}""".formatted(OffsetDateTime.now().plusDays(3)))
                .andExpect(status().isCreated()));

        mvc.perform(get(EVENTS).param("tag", tag.toUpperCase(Locale.ROOT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagination.total").value(1))
                .andExpect(jsonPath("$.data[0].id").value(eventId));
        mvc.perform(get(EVENTS).param("tag", "інший" + suffix))
                .andExpect(jsonPath("$.pagination.total").value(0));
    }

    @Test
    @DisplayName("неприпустимий тег — 400 з полем tags")
    void invalidTagIsRejected() throws Exception {
        sendJson(post(ORGANIZATIONS), adminToken, """
                {"name":"Клуб %s","slug":"club-%s","headEmail":"%s","tags":["#дебати"]}"""
                .formatted(suffix, suffix, head.email()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("tags"));
    }

    @Test
    @DisplayName("TC-010, FR-018: пошук за словоформою й описом")
    void searchByWordFormAndDescription() throws Exception {
        createOrganization("[]");

        mvc.perform(get(ORGANIZATIONS).param("q", suffix + " дебатів"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagination.total").value(1))
                .andExpect(jsonPath("$.data[0].slug").value("club-" + suffix));
    }

    @Test
    @DisplayName("FR-015: архівує лише Global Admin; організація й події зникають для гостей і повертаються")
    void archiveLifecycle() throws Exception {
        String path = createOrganization("[]");
        String event = EVENTS + "/" + id(sendJson(post(path + "/events"), headToken, """
                {"title":"Відкрита гра","startsAt":"%s"}""".formatted(OffsetDateTime.now().plusDays(3)))
                .andExpect(status().isCreated()));
        String organizationId = path.substring(path.lastIndexOf('/') + 1);

        perform(post(path + "/archive"), userToken).andExpect(status().isForbidden());
        perform(post(path + "/archive"), headToken).andExpect(status().isForbidden());
        perform(post(path + "/archive"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").value(notNullValue()));
        perform(post(path + "/archive"), adminToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // гість і звичайний користувач: організації немає ні в каталозі, ні за id; подій теж
        mvc.perform(get(ORGANIZATIONS).param("q", suffix)).andExpect(jsonPath("$.pagination.total").value(0));
        mvc.perform(get(path)).andExpect(status().isNotFound());
        perform(get(path), userToken).andExpect(status().isNotFound());
        mvc.perform(get(event)).andExpect(status().isNotFound());
        mvc.perform(get(event + "/calendar.ics")).andExpect(status().isNotFound());
        mvc.perform(get(EVENTS).param("organizationId", organizationId))
                .andExpect(jsonPath("$.pagination.total").value(0));

        // голова й адміністратор бачать профіль; список архіву — лише адміністратор
        perform(get(path), headToken).andExpect(status().isOk());
        perform(get(path), adminToken).andExpect(status().isOk());
        perform(get(ORGANIZATIONS).param("archived", "true").param("q", suffix), adminToken)
                .andExpect(jsonPath("$.pagination.total").value(1));
        perform(get(ORGANIZATIONS).param("archived", "true"), userToken).andExpect(status().isForbidden());
        mvc.perform(get(ORGANIZATIONS).param("archived", "true")).andExpect(status().isUnauthorized());

        // нові події й підписка недоступні
        sendJson(post(path + "/events"), headToken, """
                {"title":"Ще одна гра","startsAt":"%s"}""".formatted(OffsetDateTime.now().plusDays(4)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ORGANIZATION_ARCHIVED"));
        perform(post(path + "/subscription"), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ORGANIZATION_ARCHIVED"));

        perform(post(path + "/unarchive"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").value(nullValue()));
        mvc.perform(get(path)).andExpect(status().isOk());
        mvc.perform(get(event)).andExpect(status().isOk());
        mvc.perform(get(EVENTS).param("organizationId", organizationId))
                .andExpect(jsonPath("$.pagination.total").value(1));
    }
}
