package ua.edu.ukma.community.organization;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;


@Schema(description = "Студентська організація")
public record Organization(
        @Schema(description = "Ідентифікатор", example = "3f6c1f0e-8a2b-4c1d-9e7a-1b2c3d4e5f60",
                requiredMode = Schema.RequiredMode.REQUIRED)
        UUID id,

        @Schema(description = "Назва", example = "Дебатний клуб НаУКМА", requiredMode = Schema.RequiredMode.REQUIRED)
        String name,

        @Schema(description = "Унікальний людиночитаний ідентифікатор для URL", example = "debate-club",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String slug,

        @Schema(description = "Опис діяльності",
                example = "Щотижневі тренування з британського парламентського формату")
        String description,

        @ArraySchema(arraySchema = @Schema(description = "Теги в нижньому регістрі, за абеткою (FR-019); "
                + "порожній список, якщо тегів немає", requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(example = "дебати"))
        List<String> tags,

        @Schema(description = "Instagram-акаунт без @, з якого скрейпер збирає події", example = "ukma.debate")
        String instagramHandle,

        @Schema(description = "Контактна пошта організації", example = "debate@ukma.edu.ua")
        String contactEmail,

        @Schema(description = "Посилання на логотип у сховищі; null, якщо логотип не завантажено",
                example = "https://project.supabase.co/storage/v1/object/public/images/"
                        + "organizations/3f6c1f0e-8a2b-4c1d-9e7a-1b2c3d4e5f60/logo-1a2b3c.png")
        String logoUrl,

        @Schema(description = "Публікувати спаршені події без модерації (FR-029); за замовчуванням вимкнено",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean autoPublish,

        @Schema(description = "Коли організацію архівовано (FR-015); null — активна. Архівовану бачать лише "
                + "Global Admin і її голови", nullable = true)
        OffsetDateTime archivedAt,

        @Schema(description = "Час створення (ISO 8601)", example = "2026-09-01T10:00:00+03:00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        OffsetDateTime createdAt,

        @Schema(description = "Час останньої зміни (ISO 8601)", example = "2026-09-15T12:30:00+03:00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        OffsetDateTime updatedAt
) {

    public Organization {
        // порядок тегів однаковий незалежно від сховища: PostgreSQL сортує за своєю колацією, пам'ять — ніяк
        tags = tags == null ? List.of() : tags.stream().sorted(OrganizationTags.ORDER).toList();
    }

    /** Архівована організація не показується в каталогах, а її події — у дайджесті (FR-015). */
    @JsonIgnore
    public boolean isArchived() {
        return archivedAt != null;
    }

    public Organization withLogo(String newLogoUrl, OffsetDateTime now) {
        return new Organization(id, name, slug, description, tags, instagramHandle, contactEmail, newLogoUrl,
                autoPublish, archivedAt, createdAt, now);
    }

    public Organization archived(OffsetDateTime now) {
        return new Organization(id, name, slug, description, tags, instagramHandle, contactEmail, logoUrl,
                autoPublish, now, createdAt, now);
    }

    public Organization restored(OffsetDateTime now) {
        return new Organization(id, name, slug, description, tags, instagramHandle, contactEmail, logoUrl,
                autoPublish, null, createdAt, now);
    }
}
