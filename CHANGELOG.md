# Changelog

Усі значущі зміни в цьому проєкті будуть задокументовані в цьому файлі.

Формат ґрунтується на [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
і цей проєкт дотримується [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Scraper Worker (C-07, FR-023, FR-024, FR-026): за розкладом `scraper.cron` (за замовчуванням раз на день, о 07:17) бере останні пости увімкнених Instagram-джерел через Instagram Graph API (Business Discovery), Gemini розпізнає в підписі назву, час, місце й опис, а `EventService.ingest` створює подію на модерацію або одразу публікує. Тимчасовий збій Instagram повторюється до 3 разів, збій одного джерела не зупиняє інші й видно голові як статус останнього запуску (NFR-007, FR-028). Без ключів `INSTAGRAM_USER_ID`, `INSTAGRAM_ACCESS_TOKEN`, `GEMINI_API_KEY` збір вимкнено
- Дедуплікація між джерелами (FR-026): подія з тією самою назвою (без регістру, емодзі й розділових знаків) і часом у межах 15 хв не створюється вдруге; `DedupKey` зводить час до UTC
- `ScrapedEvent` несе місце й опис події (FR-024)
- Тести `InstagramGraphPostFetcherTest`, `GeminiEventExtractorTest` (фальшивий HTTP-сервер, без справжніх ключів) і `ScraperWorkerTest`
- Тести JDBC-репозиторіїв на вбудованому PostgreSQL 17 (`embedded-postgres`, без Docker, працює в CI): дошка, користувачі, голови; паралельні підтвердження з кількох екземплярів сервісу (TC-034, `FOR UPDATE`)
- Модуль «Дошка оголошень» (C-06, FR-043–FR-053): оголошення `TEAM`/`LEISURE`, відгуки з підтвердженням і відхиленням, відкликання відгуку, ручне закриття й видалення
- Контакт автора повертається лише автору й підтвердженим відгукувачам; не потрапляє в логи й тіла помилок валідації (NFR-009)
- Автозакриття оголошення, коли заповнено всі місця (в одній транзакції з `SELECT ... FOR UPDATE`, NFR-006) і після дедлайну (`BoardScheduler`, раз на 5 хв)
- Міграція `V6__create_board.sql`: таблиці `advert`, `advert_response`
- Коди помилок `ADVERT_NOT_FOUND`, `REPLY_NOT_FOUND`, `OWN_ADVERT`, `ALREADY_REPLIED`, `ADVERT_CLOSED`
- Ім'я та прізвище користувача (FR-069): необов'язкові поля при реєстрації, `PATCH /auth/me` для зміни; показуються замість ідентифікатора в оголошеннях (`authorName`), відгуках (`userName`), списку голів (`name`) і журналі ролей (`targetName`, `actorName`). Міграція `V7__add_user_names.sql`
- Скидання пароля (FR-065): `POST /auth/password-reset` надсилає код на пошту, `POST /auth/password-reset/confirm` задає новий пароль. Код з тими самими обмеженнями, що й при реєстрації (15 хв, 5 спроб, раз на хвилину); невідома пошта не розкривається
- `newPassword` не повертається в тілі помилки валідації (як `password` і `code`)
- Теги організацій (FR-014, FR-016, FR-019): поле `tags` при створенні й редагуванні (до 10, нормалізуються до нижнього регістру, без дублікатів), фільтр каталогу `GET /organizations?tag=`, список тегів з кількістю `GET /organizations/tags`. Словник `tag` і зв'язок `organization_tag`
- Архівування організацій (FR-015): `POST /organizations/{id}/archive` і `/unarchive` (лише Global Admin). Архівована організація зникає з каталогу, її події — з дайджесту, деталей і експорту в календар; профіль бачать лише Global Admin і її голови; `GET /organizations?archived=true` — список архіву для адміна. Нові події, публікація й підписка → `409 ORGANIZATION_ARCHIVED`; пости скрейпера ігноруються
- Міграція `V10__add_organization_tags_and_archive.sql`: `organization.archived_at`, таблиці `tag`, `organization_tag`
- Тести `JdbcOrganizationRepository` на справжньому PostgreSQL і наскрізний `OrganizationFlowIntegrationTest`
- Фільтр дайджесту подій за тегом організації (FR-039, TC-005): `GET /events?tag=`, поєднується з `organizationId` і датами
- Джерела подій (FR-021, FR-022, FR-028): голова підключає Instagram-акаунт організації (username, @username чи посилання на профіль), вмикає, вимикає й видаляє його; у кожного джерела видно час, статус і помилку останнього запуску збору. `GET/POST /organizations/{id}/sources`, `PATCH/DELETE /organizations/{id}/sources/{sourceId}`. Коди помилок `SOURCE_NOT_FOUND`, `SOURCE_ALREADY_EXISTS`
- Міграція `V11__create_scraper_source.sql`: таблиця `scraper_source`, зовнішній ключ `event.source_id` → `scraper_source` (`ON DELETE SET NULL`: видалення джерела лишає події)
- Надійність R6: листи підписникам про нову подію йдуть через чергу `announcement` (міграція V12) з повторами 1 хв, 5 хв, 30 хв, 2 год; після п'яти невдач — `FAILED`, подію зняли з публікації — `CANCELLED`; два поди не надсилають той самий лист (`FOR UPDATE SKIP LOCKED`)
- Надійність R7: файли, які Supabase не видалив, повторюються з черги `storage_cleanup` (міграція V13); щойно завантажений файл прибирається при будь-якому збої запису в БД; заміна логотипу чи постера видаляє саме замінений файл
- Тести `JdbcEventRepository` і `JdbcSubscriptionRepository` на справжньому PostgreSQL: межі дайджесту, `null`-фільтри (інцидент #110), унікальність поста скрейпера, каскади, відбір активних підписників

### Changed

- Build and Deploy не перезбирає образи, які `Publish Images` уже опублікував для цього коміту (тег = SHA): бере їхні digest із GHCR і збирає лише відсутні
- CI: інтеграційні тести (job `Integration Tests`, `@Tag("integration")`, PostgreSQL у Testcontainers) запускаються й на кожному PR, а не лише після злиття в `main`: зламана міграція чи SQL-запит тепер видно до злиття
- Одна база даних: дані сервісу живуть лише в PostgreSQL (у Minikube — CloudNativePG, у docker-compose — контейнер `db`). Варіант із Supabase Postgres через `DB_URL` прибрано з документації, `docs/db/` видалено. Supabase лишається тільки як сховище картинок (Storage, бакет `images`). В `infra/README.md` додано підключення до БД у кластері; Supabase Storage і SMTP додано на діаграми розгортання й компонентів і в HLD

- Пошук у каталозі організацій (FR-018, TC-010) іде за назвою, описом, slug і тегами, без урахування закінчень слів («дебати» знаходить «Дебатний клуб»); кожне слово запиту має знайтися
- Надійність (Лаб 9): лист з кодом підтвердження чи скидання пароля надсилається лише після збереження коду в БД і поза монітором сервісу; якщо лист не пішов, новий акаунт видаляється, а при повторному коді повертається попередній (R9)
- Порушення обмежень БД повертають 409 з доменним кодом (`SLUG_ALREADY_EXISTS`, `EMAIL_ALREADY_REGISTERED` тощо) або новим `CONFLICT` замість 500; обірване завантаження файлу — 400 `MALFORMED_REQUEST` (R11)
- Тайм-аут SQL-запитів 5 с (`spring.jdbc.template.query-timeout`, змінна `DB_QUERY_TIMEOUT`); тайм-аути Hikari перенесено з `deployment.yaml` в `application.properties` (R8)
- `requestId` з тіла помилки тепер є в заголовку `X-Request-Id` і в кожному рядку логу запиту, зокрема у фонових задачах (R4)
- SpotBugs: прибрано `VA_FORMAT_STRING_USES_NEWLINE` у `JdbcEventRepository` і `RCN_REDUNDANT_NULLCHECK_OF_NONNULL_VALUE` у `JdbcSubscriptionRepository` (`SELECT EXISTS` замість `COUNT(*)`), `NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE` у `GlobalExceptionHandler`, `UPM_UNCALLED_PRIVATE_METHOD` у `GlobalExceptionHandlerTest`
- SpotBugs: прибрано решту знахідок. `UNSAFE_HASH_EQUALS` (порівняння хешів коду за сталий час), `TRUNCATE` у `TestDatabase` — один сталий запит замість склеєного рядка, null-безпечне ім'я файлу міграції. Обґрунтовані винятки в `spotbugs-exclude.xml`: несеріалізовне поле `ApiException` (`SE_BAD_FIELD`), джитер повторів (`PREDICTABLE_RANDOM`), перевірений `X-Request-Id` (`HTTP_RESPONSE_SPLITTING`), довірений SQL міграцій і спільний `DataSource` у `TestDatabase`
- Тести з PostgreSQL (`Jdbc*RepositoryTest`, `DatabaseConflictsPostgresTest`, `QueryTimeoutTest`) і `OrganizationFlowIntegrationTest` позначено `@Tag("integration")`: без цього вони потрапляли в швидкий набір, якому Docker не потрібен
- Static Analysis (`sonar.yml`) запускає й повільний набір тестів: покриття Jdbc-репозиторіїв і контролерів, які перевіряють лише інтеграційні тести, тепер потрапляє в звіт JaCoCo для Sonar (`jacoco-report-with-integration` після Failsafe). Без цього «Coverage on New Code» не досягав 80 %

## [1.0.1] - 2026-11-08

### Refactoring

- Замініть магічне число на константу в `CalendarExportService.utf8Length` (UTF-8 code point boundaries)
- Витяг надано у спільний доступ `@ImageUploadErrorResponses` анотація для відповідей про помилки OpenAPI при завантаженні зображень
- Замініть магічне число символьною константою та виправте дужки/довжину рядка в `GlobalExceptionHandler`
- Розкласти умовний вираз у `Event.approve` у пойменовані предикати (`fromPending`, `fromUnpublished`, `republishUnverified`)

## [1.0.0] - 2026-11-02

### Added

- Початкова базова версія проміжного випуску