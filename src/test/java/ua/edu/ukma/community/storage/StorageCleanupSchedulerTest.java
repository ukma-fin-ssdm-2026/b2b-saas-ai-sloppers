package ua.edu.ukma.community.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("StorageCleanupScheduler")
class StorageCleanupSchedulerTest {

    @Test
    @DisplayName("кожен запуск повторює видалення файлів, яким настав час")
    void delegatesToService() {
        ImageService images = mock(ImageService.class);
        when(images.retryCleanup()).thenReturn(2, 0);
        StorageCleanupScheduler scheduler = new StorageCleanupScheduler(images);

        scheduler.retryDue();
        scheduler.retryDue();

        verify(images, times(2)).retryCleanup();
    }
}
