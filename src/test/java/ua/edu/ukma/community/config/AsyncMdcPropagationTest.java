package ua.edu.ukma.community.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("R4: фонові задачі логують з requestId запиту, що їх запустив")
class AsyncMdcPropagationTest {

    private final ThreadPoolTaskExecutor executor = AsyncConfig.boundedExecutor("test-", 1, 10);

    @AfterEach
    void tearDown() {
        executor.shutdown();
        MDC.clear();
    }

    @Test
    @DisplayName("задача бачить MDC того, хто її поставив; наступна задача без MDC не бачить чужого id")
    void propagatesCallerMdcAndCleansUp() throws Exception {
        executor.initialize();
        List<String> seen = Collections.synchronizedList(new ArrayList<>());

        MDC.put("requestId", "req_0123456789abcdef");
        executor.submit(() -> seen.add(MDC.get("requestId"))).get(5, TimeUnit.SECONDS);
        MDC.clear();
        executor.submit(() -> seen.add(String.valueOf(MDC.get("requestId")))).get(5, TimeUnit.SECONDS);

        assertThat(seen).containsExactly("req_0123456789abcdef", "null");
    }
}
