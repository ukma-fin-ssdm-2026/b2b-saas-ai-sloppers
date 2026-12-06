package ua.edu.ukma.community.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Кореляційний ідентифікатор запиту (R4): той самий {@code requestId} — у тілі помилки, у заголовку
 * {@value #HEADER} відповіді й у кожному рядку логу цього запиту (через MDC і {@code logging.pattern.level}).
 * Тож за {@code request_id}, який користувач передав підтримці, знаходиться стектрейс.
 *
 * <p>Стоїть перед Spring Security, щоб і відповіді 401/403 від її обробників мали той самий id.
 * Ідентифікатор від проксі (ingress) у вхідному {@value #HEADER} береться як є, якщо він безпечний для
 * логу й заголовка; інакше генерується свій.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    /** Лише символи, які не зламають рядок логу чи заголовок (CWE-117, CWE-113). */
    private static final Pattern SAFE_INCOMING = Pattern.compile("[A-Za-z0-9._-]{8,64}");
    private static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".id";
    private static final int GENERATED_HEX_LENGTH = 16;

    /** Формат власних id: {@code req_} і 16 шістнадцяткових символів. */
    public static String generate() {
        return "req_" + UUID.randomUUID().toString().replace("-", "").substring(0, GENERATED_HEX_LENGTH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = requestId(request);
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    /** На error- чи async-диспетчеризації того самого запиту id не змінюється. */
    private static String requestId(HttpServletRequest request) {
        if (request.getAttribute(ATTRIBUTE) instanceof String existing) {
            return existing;
        }
        String incoming = request.getHeader(HEADER);
        String requestId = incoming != null && SAFE_INCOMING.matcher(incoming).matches() ? incoming : generate();
        request.setAttribute(ATTRIBUTE, requestId);
        return requestId;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }
}
