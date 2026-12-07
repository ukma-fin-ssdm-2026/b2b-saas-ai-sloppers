package ua.edu.ukma.community.reliability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.JdbcClientAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import ua.edu.ukma.community.support.TestDatabase;

import javax.sql.DataSource;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * R8: завислий SQL-запит не тримає потік і монітор сервісу без кінця. Перевіряємо саме налаштування з
 * {@code application.properties} на тих бінах, якими користуються репозиторії ({@link JdbcClient} поверх
 * автоналаштованого {@link JdbcTemplate}), і справжній PostgreSQL, який скасовує запит.
 */
@Tag("integration")
@DisplayName("R8: тайм-аут SQL-запитів")
class QueryTimeoutTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            // обгортка: контекст при закритті не має права закрити спільну для всіх тестів базу
            .withBean(DataSource.class, () -> new DelegatingDataSource(TestDatabase.dataSource()))
            .withConfiguration(AutoConfigurations.of(JdbcTemplateAutoConfiguration.class,
                    JdbcClientAutoConfiguration.class));

    @Test
    @DisplayName("application.properties задає 5 с для JdbcTemplate, через який працює JdbcClient")
    void defaultTimeoutComesFromApplicationProperties() {
        runner.run(context -> assertThat(context.getBean(JdbcTemplate.class).getQueryTimeout()).isEqualTo(5));
    }

    @Test
    @DisplayName("запит, довший за тайм-аут, PostgreSQL скасовує, а репозиторій отримує DataAccessException")
    void hangingQueryIsCancelled() {
        runner.withPropertyValues("spring.jdbc.template.query-timeout=1s").run(context -> {
            JdbcClient jdbc = context.getBean(JdbcClient.class);
            long started = System.nanoTime();

            assertThatThrownBy(() -> jdbc.sql("SELECT pg_sleep(10)").query().listOfRows())
                    .isInstanceOf(DataAccessException.class);

            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
        });
    }
}
