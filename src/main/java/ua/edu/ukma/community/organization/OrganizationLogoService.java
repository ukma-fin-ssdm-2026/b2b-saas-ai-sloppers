package ua.edu.ukma.community.organization;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.community.config.AsyncConfig;
import ua.edu.ukma.community.storage.ImageService;
import ua.edu.ukma.community.storage.ImageSwap;

import java.util.UUID;


@Service
public class OrganizationLogoService {

    private final OrganizationService organizations;
    private final ImageService images;

    public OrganizationLogoService(OrganizationService organizations, ImageService images) {
        this.organizations = organizations;
        this.images = images;
    }

    /**
     * Файл спершу в сховище, потім посилання в БД. Якщо запис у БД не вдався з будь-якої причини (організацію
     * видалили, БД недоступна), щойно завантажений файл прибирається (R7). Видаляється той попередній файл,
     * який справді замінено, а не прочитаний до завантаження: паралельне завантаження не лишить сироти.
     */
    public Organization upload(UUID organizationId, MultipartFile file) {
        organizations.get(organizationId);
        String url = images.store(folder(organizationId), "logo", file);
        ImageSwap<Organization> swap;
        try {
            swap = organizations.swapLogo(organizationId, url);
        } catch (RuntimeException e) {
            images.deleteQuietly(url);
            throw e;
        }
        images.deleteQuietly(swap.previousUrl());
        return swap.updated();
    }

    public void delete(UUID organizationId) {
        if (organizations.get(organizationId).logoUrl() == null) {
            return;
        }
        images.deleteQuietly(organizations.swapLogo(organizationId, null).previousUrl());
    }

    /**
     * Прибирає файли організації у фоні (Lab 09, R2): після коміту видалення і в окремому пулі
     * {@link AsyncConfig#STORAGE_CLEANUP}. {@code DELETE /organizations/{id}} відповідає одразу,
     * не чекаючи Supabase, і не тримає монітор {@code OrganizationService}.
     */
    @Async(AsyncConfig.STORAGE_CLEANUP)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationDeleted(OrganizationDeleted deleted) {
        images.deleteFolderQuietly(folder(deleted.organizationId()));
    }

    static String folder(UUID organizationId) {
        return "organizations/" + organizationId;
    }
}
