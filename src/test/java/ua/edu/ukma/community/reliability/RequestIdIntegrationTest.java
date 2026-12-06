package ua.edu.ukma.community.reliability;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ua.edu.ukma.community.auth.CodeSender;
import ua.edu.ukma.community.common.RequestIdFilter;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * R4 наскрізно: id у тілі помилки збігається із заголовком {@code X-Request-Id} — і для помилок контролерів,
 * і для 401 від Spring Security, яка спрацьовує раніше за них.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("inmemory")
@DisplayName("R4: requestId у відповіді = заголовок X-Request-Id")
class RequestIdIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @MockitoBean
    CodeSender codeSender;

    private void assertBodyIdMatchesHeader(MockHttpServletRequestBuilder request, int status) throws Exception {
        MvcResult result = mvc.perform(request).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        String header = result.getResponse().getHeader(RequestIdFilter.HEADER);
        String body = json.readTree(result.getResponse().getContentAsString()).at("/error/requestId").asText();
        assertThat(header).matches("^req_[0-9a-f]{16}$");
        assertThat(body).isEqualTo(header);
    }

    @Test
    @DisplayName("404 від контролера")
    void controllerError() throws Exception {
        assertBodyIdMatchesHeader(get("/api/v1/organizations/" + UUID.randomUUID()), 404);
    }

    @Test
    @DisplayName("401 від Spring Security (фільтр стоїть перед нею)")
    void securityError() throws Exception {
        assertBodyIdMatchesHeader(post("/api/v1/organizations").contentType(MediaType.APPLICATION_JSON).content("{}"),
                401);
    }

    @Test
    @DisplayName("успішна відповідь теж має X-Request-Id")
    void successHasHeader() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/organizations")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getHeader(RequestIdFilter.HEADER)).isNotBlank();
    }
}
