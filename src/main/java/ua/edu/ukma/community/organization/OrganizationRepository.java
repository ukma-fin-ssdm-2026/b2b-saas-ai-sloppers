package ua.edu.ukma.community.organization;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;


public interface OrganizationRepository {

    Optional<Organization> findById(UUID id);

    Optional<Organization> findBySlug(String slug);

    /** Усі організації, зокрема архівовані, разом з тегами. */
    List<Organization> findAll();

    /** Ідентифікатори архівованих організацій: їхні події не потрапляють у дайджест (FR-015). */
    Set<UUID> findArchivedIds();

    /** Ідентифікатори організацій з тегом {@code tag} (уже нормалізованим), зокрема архівованих. */
    Set<UUID> findIdsByTag(String tag);

    boolean existsBySlug(String slug, UUID excludedId);

    /** Зберігає організацію разом з тегами: набір тегів у сховищі стає рівно {@code organization.tags()}. */
    Organization save(Organization organization);

    boolean deleteById(UUID id);
}
