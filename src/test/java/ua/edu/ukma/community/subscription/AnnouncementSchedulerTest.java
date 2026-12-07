package ua.edu.ukma.community.subscription;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("AnnouncementScheduler")
class AnnouncementSchedulerTest {

    @Test
    @DisplayName("кожен запуск доставляє листи, яким настав час повторної спроби")
    void delegatesToService() {
        AnnouncementService announcements = mock(AnnouncementService.class);
        when(announcements.deliverDue()).thenReturn(3, 0);
        AnnouncementScheduler scheduler = new AnnouncementScheduler(announcements);

        scheduler.retryDue();
        scheduler.retryDue();

        verify(announcements, times(2)).deliverDue();
    }
}
