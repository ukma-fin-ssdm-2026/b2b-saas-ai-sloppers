package ua.edu.ukma.community.common;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RequestIdFilter (R4)")
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /** «Обробник запиту», що запам'ятовує, який requestId бачив у MDC. */
    private static final class MdcCapturingServlet extends HttpServlet {
        // HttpServlet серіалізовний; цей обробник живе лише в тесті, тож версія формальна
        private static final long serialVersionUID = 1L;

        private final AtomicReference<String> seen = new AtomicReference<>();

        @Override
        protected void service(HttpServletRequest req, HttpServletResponse resp) {
            seen.set(MDC.get(RequestIdFilter.MDC_KEY));
        }
    }

    /** Проганяє запит через фільтр і повертає requestId, який бачив обробник у MDC. */
    private String filter(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        MdcCapturingServlet handler = new MdcCapturingServlet();
        filter.doFilter(request, response, new MockFilterChain(handler));
        return handler.seen.get();
    }

    @Test
    @DisplayName("без вхідного заголовка: новий id — у MDC під час запиту й у заголовку відповіді; після — MDC чистий")
    void generatesIdForRequest() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        String seen = filter(new MockHttpServletRequest("GET", "/api/v1/events"), response);

        assertThat(seen).matches("^req_[0-9a-f]{16}$");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(seen);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    @DisplayName("безпечний id від проксі (ingress) береться як є")
    void reusesSafeIncomingId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/events");
        request.addHeader(RequestIdFilter.HEADER, "4f1c2e9a8b7d6c5e4f3a2b1c0d9e8f7a");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(filter(request, response)).isEqualTo("4f1c2e9a8b7d6c5e4f3a2b1c0d9e8f7a");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("4f1c2e9a8b7d6c5e4f3a2b1c0d9e8f7a");
    }

    @ParameterizedTest(name = "«{0}» замінюється власним id")
    @ValueSource(strings = {"short", "fake\nERROR forged log line", "id with spaces 12345",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void replacesUnsafeIncomingId(String incoming) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/events");
        request.addHeader(RequestIdFilter.HEADER, incoming);

        assertThat(filter(request, new MockHttpServletResponse())).matches("^req_[0-9a-f]{16}$");
    }

    @Test
    @DisplayName("та сама диспетчеризація запиту (напр., error) не отримує новий id")
    void sameRequestKeepsItsId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/events");

        String first = filter(request, new MockHttpServletResponse());
        // OncePerRequestFilter пропускає повторний прохід тієї самої диспетчеризації; знімаємо його позначку,
        // щоб змоделювати окрему (error) диспетчеризацію того самого запиту
        request.removeAttribute(filter.getClass().getName() + ".FILTERED");
        String second = filter(request, new MockHttpServletResponse());

        assertThat(second).isEqualTo(first);
    }
}
