package ua.edu.ukma.community.subscription;

import org.springframework.stereotype.Service;
import ua.edu.ukma.community.organization.OrganizationService;

import java.util.UUID;

@Service
public class SubscriptionService {

    private final SubscriptionRepository subscriptions;
    private final OrganizationService organizations;

    /** Підписка й відписка; листи про нові події надсилає {@link AnnouncementService}. */
    public SubscriptionService(SubscriptionRepository subscriptions, OrganizationService organizations) {
        this.subscriptions = subscriptions;
        this.organizations = organizations;
    }

    public boolean isSubscribed(UUID organizationId, UUID userId) {
        organizations.get(organizationId);
        return subscriptions.exists(organizationId, userId);
    }

    /** На архівовану організацію не підписатися: її події не публікуються (FR-015); відписатися можна завжди. */
    public void subscribe(UUID organizationId, UUID userId) {
        organizations.requireActive(organizationId);
        subscriptions.subscribe(organizationId, userId);
    }

    public void unsubscribe(UUID organizationId, UUID userId) {
        organizations.get(organizationId);
        subscriptions.unsubscribe(organizationId, userId);
    }
}
