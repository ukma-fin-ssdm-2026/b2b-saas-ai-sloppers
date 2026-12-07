package ua.edu.ukma.community.storage;

/**
 * Файлове сховище для картинок. Основна реалізація — Supabase Storage ({@link SupabaseImageStorage}).
 */
public interface ImageStorage {

    /**
     * Зберігає файл під ключем {@code key} (шлях усередині бакета) і повертає його публічний URL.
     */
    String upload(String key, byte[] data, String contentType);

    /**
     * Видаляє файл, не кидаючи винятків.
     *
     * @return {@code true}, якщо файлу більше немає (зокрема URL не з цього сховища чи {@code null});
     *         {@code false} — видалити не вдалося, варто повторити (R7)
     */
    boolean deleteQuietly(String publicUrl);

    /**
     * Видаляє всі файли папки, не кидаючи винятків.
     *
     * @return {@code true}, якщо прибрано все; {@code false} — частина файлів лишилася, варто повторити (R7)
     */
    boolean deleteFolderQuietly(String folder);
}
