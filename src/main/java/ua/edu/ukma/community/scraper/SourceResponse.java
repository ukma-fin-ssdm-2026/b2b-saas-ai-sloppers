package ua.edu.ukma.community.scraper;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "Джерело подій організації з результатом останнього запуску збору")
public record SourceResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID organizationId,
        @Schema(example = "INSTAGRAM", requiredMode = Schema.RequiredMode.REQUIRED) SourceType type,
        @Schema(description = "Ім'я Instagram-акаунта без @, у нижньому регістрі", example = "ukma.debate",
                requiredMode = Schema.RequiredMode.REQUIRED) String handle,
        @Schema(description = "Канонічне посилання на профіль", example = "https://www.instagram.com/ukma.debate/",
                requiredMode = Schema.RequiredMode.REQUIRED) String url,
        @Schema(description = "Чи опитує воркер це джерело (FR-022)", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean enabled,
        @Schema(description = "Останній запуск збору (FR-028); null — ще не запускався", nullable = true)
        OffsetDateTime lastRunAt,
        @Schema(description = "Результат останнього запуску; null — ще не запускався", nullable = true)
        RunStatus lastRunStatus,
        @Schema(description = "Що пішло не так, лише для FAILED", example = "Акаунт приватний", nullable = true)
        String lastError,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime updatedAt
) {

    public static SourceResponse from(ScraperSource s) {
        return new SourceResponse(s.id(), s.organizationId(), s.type(), s.handle(), s.url(), s.enabled(),
                s.lastRunAt(), s.lastRunStatus(), s.lastError(), s.createdAt(), s.updatedAt());
    }
}
