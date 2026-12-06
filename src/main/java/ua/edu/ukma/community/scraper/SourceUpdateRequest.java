package ua.edu.ukma.community.scraper;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Увімкнення чи вимкнення збору з джерела (FR-022)")
public record SourceUpdateRequest(
        @Schema(description = "false — воркер перестає опитувати джерело, зібрані події лишаються",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "Поле enabled обов'язкове")
        Boolean enabled
) {
}
