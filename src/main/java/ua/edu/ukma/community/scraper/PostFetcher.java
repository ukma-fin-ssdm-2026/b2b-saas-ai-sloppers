package ua.edu.ukma.community.scraper;

import java.util.List;

/** Звідки скрейпер бере пости. Основна реалізація — {@link InstagramGraphPostFetcher}. */
public interface PostFetcher {

    /**
     * Останні пости публічного професійного акаунта.
     *
     * @param handle username без {@code @}, уже перевірений {@link InstagramAccount}
     * @throws ScraperException якщо Instagram недоступний або акаунт прочитати не можна
     */
    List<InstagramPost> recentPosts(String handle);
}
