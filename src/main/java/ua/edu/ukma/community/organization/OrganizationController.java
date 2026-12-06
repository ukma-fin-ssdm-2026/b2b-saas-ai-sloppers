package ua.edu.ukma.community.organization;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.edu.ukma.community.auth.CurrentUser;
import ua.edu.ukma.community.auth.OrgRolePolicy;
import ua.edu.ukma.community.common.ApiPaths;
import ua.edu.ukma.community.common.pagination.OffsetPage;
import ua.edu.ukma.community.config.OpenApiConfig;
import ua.edu.ukma.community.rating.RatingService;
import ua.edu.ukma.community.rating.RatingSummary;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.V1 + "/organizations")
@Tag(name = "Organizations")
public class OrganizationController {

    private static final String ORG_ID_EXAMPLE = "3f6c1f0e-8a2b-4c1d-9e7a-1b2c3d4e5f60";

    private final OrganizationService organizations;
    private final OrganizationCreationService creation;
    private final CurrentUser currentUser;
    private final OrgRolePolicy policy;
    private final RatingService ratings;

    public OrganizationController(OrganizationService organizations, OrganizationCreationService creation,
                                  CurrentUser currentUser, OrgRolePolicy policy, RatingService ratings) {
        this.organizations = organizations;
        this.creation = creation;
        this.currentUser = currentUser;
        this.policy = policy;
        this.ratings = ratings;
    }

    @GetMapping
    @Operation(operationId = "listOrganizations", summary = "Список організацій",
            description = "Публічна (доступна гостям). Лише активні організації (FR-017), пагінація зі зсувом, "
                    + "сортування за назвою. Пошук і фільтр за тегом поєднуються. Кожна організація — з рейтингом "
                    + "(FR-064). archived=true показує лише архівовані й доступний тільки Global Admin (FR-015).")
    @ApiResponse(responseCode = "200", description = "Сторінка організацій")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    public OffsetPage<OrganizationResponse> listOrganizations(
            @Parameter(description = "Пошук за назвою, описом, slug і тегами (FR-018): без урахування регістру "
                    + "й закінчень слів, кожне слово запиту має знайтися", example = "дебати")
            @RequestParam(name = "q", required = false)
            @Size(max = 100, message = "Пошуковий запит: не довше 100 символів") String q,

            @Parameter(description = "Лише організації з цим тегом (FR-019), без урахування регістру",
                    example = "волонтерство")
            @RequestParam(name = "tag", required = false)
            @Size(max = 30, message = "Тег: не довше 30 символів") String tag,

            @Parameter(description = "true — лише архівовані організації (тільки Global Admin)",
                    schema = @Schema(defaultValue = "false"))
            @RequestParam(name = "archived", defaultValue = "false") boolean archived,

            @Parameter(description = "Розмір сторінки, 1–100",
                    schema = @Schema(defaultValue = "20", minimum = "1", maximum = "100"))
            @RequestParam(name = "limit", defaultValue = "20")
            @Min(value = 1, message = "limit має бути ≥ 1")
            @Max(value = 100, message = "limit має бути ≤ 100") int limit,

            @Parameter(description = "Скільки елементів пропустити",
                    schema = @Schema(defaultValue = "0", minimum = "0"))
            @RequestParam(name = "offset", defaultValue = "0")
            @Min(value = 0, message = "offset має бути ≥ 0") int offset) {
        if (archived) {
            policy.requireGlobalAdmin(currentUser.require());
        }
        OffsetPage<Organization> page = organizations.list(q, tag, archived, limit, offset);
        Map<UUID, RatingSummary> rated = ratings.organizationSummaries(
                page.data().stream().map(Organization::id).toList());
        return page.map(o -> new OrganizationResponse(o, rated.get(o.id())));
    }

    @GetMapping("/tags")
    @Operation(operationId = "listOrganizationTags", summary = "Теги каталогу",
            description = "Публічна. Теги активних організацій з кількістю організацій, за абеткою: "
                    + "варіанти для фільтра tag у списку організацій (FR-019).")
    @ApiResponse(responseCode = "200", description = "Теги")
    public List<TagSummary> listOrganizationTags() {
        return organizations.tags();
    }

    @GetMapping("/{organizationId}")
    @Operation(operationId = "getOrganization", summary = "Організація за ідентифікатором",
            description = "Публічна (доступна гостям). З рейтингом (FR-064). Архівовану організацію бачать лише "
                    + "Global Admin і її голови, для решти — 404 (FR-015).")
    @ApiResponse(responseCode = "200", description = "Організацію знайдено")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    public OrganizationResponse getOrganization(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId) {
        Organization organization = organizations.getForViewer(organizationId, () -> currentUser.optional()
                .map(user -> user.globalAdmin() || policy.isHead(user, organizationId))
                .orElse(false));
        return new OrganizationResponse(organization, ratings.organizationSummary(organizationId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(operationId = "createOrganization", summary = "Створити організацію",
            description = "Лише Global Admin. Slug має бути унікальним. Перший голова (headEmail) "
                    + "призначається одразу: організація без голови не створюється.")
    @ApiResponse(responseCode = "201", description = "Організацію створено",
            headers = @Header(name = "Location", description = "URL нової організації",
                    schema = @Schema(type = "string", format = "uri")))
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.CONFLICT)
    public ResponseEntity<Organization> createOrganization(@Valid @RequestBody OrganizationCreateRequest request) {
        Organization created = creation.create(currentUser.require(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{organizationId}")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(operationId = "updateOrganization", summary = "Частково оновити організацію",
            description = "Суперадмін або голова цієї організації. Змінюються лише передані поля.")
    @ApiResponse(responseCode = "200", description = "Оновлену організацію повернуто")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.CONFLICT)
    public Organization updateOrganization(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId,
            @Valid @RequestBody OrganizationUpdateRequest request) {
        policy.requireHeadOrAdmin(currentUser.require(), organizationId);
        return organizations.update(organizationId, request);
    }

    @PostMapping("/{organizationId}/archive")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(operationId = "archiveOrganization", summary = "Архівувати організацію",
            description = "Лише Global Admin (FR-015). Організація зникає з каталогу й пошуку, її події — з дайджесту "
                    + "й експорту в календар. Нові події, публікація й підписка стають недоступні "
                    + "(409 ORGANIZATION_ARCHIVED). Дані не видаляються: unarchive повертає все як було.")
    @ApiResponse(responseCode = "200", description = "Організацію архівовано")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.CONFLICT)
    public Organization archiveOrganization(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId) {
        policy.requireGlobalAdmin(currentUser.require());
        return organizations.archive(organizationId);
    }

    @PostMapping("/{organizationId}/unarchive")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(operationId = "unarchiveOrganization", summary = "Повернути організацію з архіву",
            description = "Лише Global Admin (FR-015). Організація й її опубліковані майбутні події знову "
                    + "в каталогах. 409 INVALID_STATE_TRANSITION, якщо організація не в архіві.")
    @ApiResponse(responseCode = "200", description = "Організацію повернуто з архіву")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.CONFLICT)
    public Organization unarchiveOrganization(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId) {
        policy.requireGlobalAdmin(currentUser.require());
        return organizations.unarchive(organizationId);
    }

    @DeleteMapping("/{organizationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(operationId = "deleteOrganization", summary = "Видалити організацію",
            description = "Лише Global Admin. Разом з організацією видаляються її події, голови й файли.")
    @ApiResponse(responseCode = "204", description = "Організацію видалено")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    public void deleteOrganization(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId) {
        policy.requireGlobalAdmin(currentUser.require());
        organizations.delete(organizationId);
    }
}
