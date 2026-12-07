package ua.edu.ukma.community.scraper;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.edu.ukma.community.auth.CurrentUser;
import ua.edu.ukma.community.auth.OrgRolePolicy;
import ua.edu.ukma.community.common.ApiPaths;
import ua.edu.ukma.community.config.OpenApiConfig;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Джерела подій організації — лише для її голів (FR-021, FR-022, FR-028, TC-019). */
@RestController
@RequestMapping(ApiPaths.V1 + "/organizations/{organizationId}/sources")
@Tag(name = "Sources", description = "Instagram-джерела, з яких скрейпер збирає події")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class SourceController {

    private static final String ORG_ID_EXAMPLE = "3f6c1f0e-8a2b-4c1d-9e7a-1b2c3d4e5f60";
    private static final String SOURCE_ID_EXAMPLE = "50000000-0000-4000-8000-000000000001";

    private final SourceService sources;
    private final CurrentUser currentUser;
    private final OrgRolePolicy policy;

    public SourceController(SourceService sources, CurrentUser currentUser, OrgRolePolicy policy) {
        this.sources = sources;
        this.currentUser = currentUser;
        this.policy = policy;
    }

    @GetMapping
    @Operation(operationId = "listSources", summary = "Джерела організації",
            description = "Голова організації. Кожне джерело — з часом і статусом останнього запуску збору (FR-028).")
    @ApiResponse(responseCode = "200", description = "Джерела, від найстарішого")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    public List<SourceResponse> listSources(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId) {
        policy.requireHead(currentUser.require(), organizationId);
        return sources.list(organizationId).stream().map(SourceResponse::from).toList();
    }

    @PostMapping
    @Operation(operationId = "addSource", summary = "Підключити Instagram-джерело",
            description = "Голова організації (FR-021). Досить вставити посилання на профіль чи username — "
                    + "джерело стає активним одразу. Інший тип джерела чи посилання не на Instagram-профіль — "
                    + "400 VALIDATION_ERROR з поясненням; уже підключений акаунт — 409 SOURCE_ALREADY_EXISTS; "
                    + "організація в архіві — 409 ORGANIZATION_ARCHIVED.")
    @ApiResponse(responseCode = "201", description = "Джерело підключено",
            headers = @Header(name = "Location", description = "URL джерела",
                    schema = @Schema(type = "string", format = "uri")))
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.CONFLICT)
    public ResponseEntity<SourceResponse> addSource(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId,
            @Valid @RequestBody SourceCreateRequest request) {
        policy.requireHead(currentUser.require(), organizationId);
        ScraperSource created = sources.add(organizationId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{sourceId}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(SourceResponse.from(created));
    }

    @PatchMapping("/{sourceId}")
    @Operation(operationId = "updateSource", summary = "Увімкнути чи вимкнути джерело",
            description = "Голова організації (FR-022). Вимкнене джерело воркер не опитує; зібрані події лишаються.")
    @ApiResponse(responseCode = "200", description = "Джерело оновлено")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    public SourceResponse updateSource(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId,
            @Parameter(description = "Ідентифікатор джерела (UUID)", example = SOURCE_ID_EXAMPLE)
            @PathVariable("sourceId") UUID sourceId,
            @Valid @RequestBody SourceUpdateRequest request) {
        policy.requireHead(currentUser.require(), organizationId);
        return SourceResponse.from(sources.setEnabled(organizationId, sourceId, request.enabled()));
    }

    @DeleteMapping("/{sourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteSource", summary = "Видалити джерело",
            description = "Голова організації (FR-022). Зібрані з джерела події лишаються.")
    @ApiResponse(responseCode = "204", description = "Джерело видалено")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "401", ref = OpenApiConfig.UNAUTHORIZED)
    @ApiResponse(responseCode = "403", ref = OpenApiConfig.FORBIDDEN)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.NOT_FOUND)
    public void deleteSource(
            @Parameter(description = "Ідентифікатор організації (UUID)", example = ORG_ID_EXAMPLE)
            @PathVariable("organizationId") UUID organizationId,
            @Parameter(description = "Ідентифікатор джерела (UUID)", example = SOURCE_ID_EXAMPLE)
            @PathVariable("sourceId") UUID sourceId) {
        policy.requireHead(currentUser.require(), organizationId);
        sources.delete(organizationId, sourceId);
    }
}
