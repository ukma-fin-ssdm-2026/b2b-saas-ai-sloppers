package ua.edu.ukma.community.organization;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Тег каталогу й кількість активних організацій з ним (для фільтра, FR-019)")
public record TagSummary(
        @Schema(description = "Тег у нижньому регістрі", example = "дебати",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name,

        @Schema(description = "Скільки активних (не архівованих) організацій мають цей тег", example = "2",
                requiredMode = Schema.RequiredMode.REQUIRED)
        long organizations
) {
}
