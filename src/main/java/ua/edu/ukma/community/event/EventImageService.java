package ua.edu.ukma.community.event;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.community.storage.ImageService;
import ua.edu.ukma.community.storage.ImageSwap;

import java.util.UUID;


@Service
public class EventImageService {

    private final EventService events;
    private final ImageService images;

    public EventImageService(EventService events, ImageService images) {
        this.events = events;
        this.images = images;
    }

    /**
     * Файл спершу в сховище, потім посилання в БД; будь-який збій запису (подію видалили, БД недоступна)
     * прибирає щойно завантажений файл (R7). Видаляється саме той попередній файл, який замінено.
     */
    public Event upload(UUID eventId, MultipartFile file) {
        Event current = events.get(eventId);
        current.requireNotRejected("змінити картинку");
        String url = images.store(folder(current), "image", file);
        ImageSwap<Event> swap;
        try {
            swap = events.swapImage(eventId, url);
        } catch (RuntimeException e) {
            images.deleteQuietly(url);
            throw e;
        }
        images.deleteQuietly(swap.previousUrl());
        return swap.updated();
    }

    public void delete(UUID eventId) {
        if (events.get(eventId).imageUrl() == null) {
            return;
        }
        images.deleteQuietly(events.swapImage(eventId, null).previousUrl());
    }

    static String folder(Event event) {
        return "organizations/" + event.organizationId() + "/events/" + event.id();
    }
}
