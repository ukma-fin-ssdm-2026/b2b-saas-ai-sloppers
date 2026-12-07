package ua.edu.ukma.community.scraper;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Підключення джерела подій (FR-021)")
public record SourceCreateRequest(
        @Schema(description = "Instagram-акаунт організації: username, @username або посилання на профіль",
                example = "https://www.instagram.com/ukma.debate/", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Вкажіть Instagram-акаунт організації")
        @Size(max = 300, message = "Не довше 300 символів")
        String account,

        @Schema(description = "Тип джерела; підтримується лише INSTAGRAM (FR-067), він же за замовчуванням",
                example = "INSTAGRAM", defaultValue = "INSTAGRAM")
        @Size(max = 20, message = "Не довше 20 символів")
        String type
) {
}
