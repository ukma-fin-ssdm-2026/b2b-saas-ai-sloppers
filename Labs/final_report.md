# Фінальний звіт: «Студентське ком'юніті та Івенти»

Команда **b2b-saas-ai-sloppers**, стан на 08.12.2026. Як запустити проєкт і як влаштований репозиторій, описано в [README.md](../README.md). Тут ми підсумовуємо, що обіцяли, що зробили і чим це підтверджено.

## 1. Що зроблено

Обіцяне зафіксовано в [user-stories.md](../docs/requirements/user-stories.md) (US-001…US-014) і [requirements.md](../docs/requirements/requirements.md) (FR-001…FR-069, NFR-001…NFR-013). Зв'язок вимог із тестами описано в [rtm.md](../docs/requirements/rtm.md), стан компонентів у [progress.md](../docs/code-quality/progress.md).

| Блок | Історії | Вимоги | Стан                                                                                 |
|---|---|---|--------------------------------------------------------------------------------------|
| Реєстрація з поштою `@ukma.edu.ua`, код підтвердження, вхід (JWT), скидання пароля, ім'я та прізвище | US-001 | FR-001–007, FR-065, FR-069 | ✅                                                                                    |
| Ролі: Global Admin, голови, журнал змін ролей, заборона лишити організацію без голови | US-005, US-006 | FR-008–013 | ✅                                                                                    |
| Каталог організацій: пошук зі словоформами, теги, архівування, логотипи | US-004, US-005 | FR-014–020 | ✅                                                                                    |
| Джерела Instagram: підключення, вимкнення, статус останнього запуску | US-007 | FR-021, FR-022, FR-028 | ✅                                                                                    |
| Scraper Worker: Instagram Graph API + Gemini, раз на добу, дедуплікація | US-008 | FR-023–027 | ✅                                                                                    |
| Модерація подій, автопублікація, позначка «неперевірена», ручне створення | US-009, US-010 | FR-029–037 | ✅                                                                                    |
| Дайджест подій з фільтрами, деталі, експорт у Google Calendar і `.ics` | US-002, US-003 | FR-038–042 | ✅                                                                                    |
| Дошка оголошень: відгуки, приватний контакт, автозакриття | US-011–013 | FR-043–053 | ✅                                                                                    |
| Модерація користувачів: бани, скарги, заборонені слова, ліміти частоти | US-014 | FR-054–060 | ✅                                                                                    |
| Рейтинги авторів і організацій | — | FR-061–064 | ✅                                                                                    |
| Понад обсяг | — | — | ✅ підписка на організацію з листами про нові події (з повторами, R6)                 |
| React-клієнт для всіх ролей | — | — | ✅ каталоги, профілі, вхід, дошка, кабінет голови, адмінка модерації, теми оформлення |

Чого не встигли:

- **Інтеграцію зі SmartUKMA** (account-server, ui-constructor) ми передумали.
- **Експлуатаційні NFR перевірено лише частково.** Навантажувальних тестів для NFR-001 і NFR-002 не робили. Моніторингу доступності для NFR-003 немає.

## 2. Як запустити і перевірити

- **Розгорнута система:** https://b2b-saas-naukma.duckdns.org/. Працює на Kubernetes і PostgreSQL через CloudNativePG, оновлення викочує ArgoCD з гілки `deploy` ([ADR-004](../docs/architecture/decisions/ADR-004-deployment-and-gitops.md)).
- **Документація API (Swagger UI):** https://ukma-fin-ssdm-2026.github.io/b2b-saas-ai-sloppers/
- **Локально:** `docker compose up --build`. Інтерфейс відкривається на http://localhost:3000, API — на http://localhost:8080/api/v1. Без бази даних можна запустити так: `./mvnw spring-boot:run -Dspring-boot.run.profiles=inmemory`. Змінні оточення описано в [README](../README.md#запуск), Minikube — в [infra/README.md](../infra/README.md).


  Гостьовий режим (каталоги, деталі подій, експорт у календар) працює без входу. Локально адміном стає пошта з `AUTH_ADMIN_EMAILS`. У профілях `dev` і `inmemory` код підтвердження пишеться в лог бекенда.

## 3. Докази якості

| Що | Де |
|---|---|
| CI на `main`: збірка, швидкий і повільний набори тестів, фронтенд | [ci.yml на main](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/actions/workflows/ci.yml?query=branch%3Amain) |
| Тести | 392 тест-методи бекенда: модульні, інтеграційні на PostgreSQL (`@Tag("integration")`), тести надійності; 224 тести фронтенда (Vitest). Стратегія — [testing-strategy.md](../docs/testing/testing-strategy.md), план — [test-plan.md](../docs/validation/test-plan.md) |
| Покриття | Поріг `jacoco-check` — 50 % рядків, перевіряється на кожному PR. Знімок JaCoCo — [docs/testing/coverage](../docs/testing/coverage/jacoco/index.html) (62,1 % рядків на 31.10). Поточне покриття разом з інтеграційними тестами показує SonarQube Cloud (з кроку `jacoco-report-with-integration`) |
| SonarQube Cloud | [дашборд проєкту](https://sonarcloud.io/project/overview?id=ukma-fin-ssdm-2026_b2b-saas-ai-sloppers). До і після рефакторингу ([sonarcloud-report.md](../docs/refactoring/sonarcloud-report.md)): Quality Gate Passed, Maintainability A, Reliability A, Security A, 0 code smells, борг 0 хв, дублювання 0,5 %. Метрики панелі не змінились, бо рефакторинг цілив у запахи з Checkstyle і Cognitive Complexity. Єдину security-знахідку (`java:S4502`, CSRF) закрито як False positive з обґрунтуванням |
| Статичний аналіз | Checkstyle, SpotBugs + find-sec-bugs, ESLint в одному job `sonar.yml` ([static-analysis.md](../docs/code-quality/static-analysis.md)). Усі знахідки SpotBugs виправлено або обґрунтовано в `spotbugs-exclude.xml` |
| Реліз і SemVer | [Теги](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/tags): `v1.0.1` (рефакторинг, 08.11). Версія 1.0.0 — проміжний випуск 02.11, окремого тегу для неї немає. Фінальний реліз: `TODO: v1.1.0`. Зміни описано в [CHANGELOG.md](../CHANGELOG.md) (Keep a Changelog) |
| Надійність | [reliability-report.md](../docs/reliability/reliability-report.md): 11 знахідок R1–R11 з [scavenger-hunt.md](../docs/reliability/scavenger-hunt.md) виправлено. Є режими відмови (fail fast / fail safe / fail secure), повтори з джитером, health check, тести в `src/test/.../reliability/` |
| DORA і процес | [dora-summary.md](../docs/ci-cd/dora-summary.md): 5,7 розгортань на тиждень, медіанний час виконання змін 20,5 год, 0 % збоїв змін; є огляд інциденту #110/#116 і план покращень |
| Архітектура і безпека | [high-level-design.md](../docs/architecture/high-level-design.md), [ADR](../docs/architecture/decisions/), [threat-model.md](../docs/architecture/threat-model.md) (STRIDE) |

## 4. Відомі обмеження

- **Залишок R3 (продуктивність).** Каталог організацій і далі фільтрується в JVM після `findAll()`. Сортування й пагінація дайджесту однієї організації теж виконуються в JVM. Поки даних мало, це прийнятно: умови, коли до цього варто повернутися, описано в reliability-report.
- **Одна машина.** Backend працює в одному поді, обидва поди БД стоять на одному вузлі. Від падіння пода це захищає, від падіння сервера ні. Ризики T-07 і TB5 прийнято в threat-model.

## 5. Хто що зробив

- **Дарʼя Гречко (@urkarnad), Issue Tracker Lead.** Функціональні вимоги ([#18](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/18)), модель даних ([#40](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/40)), PostgreSQL і картинки ([#73](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/73)), автентифікація й авторизація ([#74](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/74)), події та календар ([#57](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/57)), план тестування ([#76](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/76)). Дошка оголошень ([#114](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/114)), теги й архів організацій ([#126](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/126), [#127](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/127)), надійність R1, R2, R6, R7 і виправлення SpotBugs ([#107](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/107), [#128](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/128)), DORA ([#113](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/113)), Scraper Worker ([#132](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/132)).
- **Максим Костинюк (@mkostinuk), Repo Maintainer.** RTM і матриця простежуваності ([#21](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/21), [#39](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/39)), Checkstyle і SpotBugs ([#58](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/58)). Модерація користувачів ([#119](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/119)), рейтинги ([#121](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/121)), UI голів, дошки й профілю ([#117](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/117)), R3 і повтори з джитером ([#110](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/110), [#116](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/116)), огляд інциденту й план покращень ([#122](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/122)).
- **Максим Гаврасієнко (@AdeptMaks), CI Maintainer.** CI-конвеєр і self-hosted runners ([#51](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/51), [#65](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/65)), NFR ([#19](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/19)), модель загроз і діаграми ([#44](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/44)). Маніфести Kubernetes і деплой ([#81](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/81), [#123](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/123)), SonarQube Cloud ([#98](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/98), [#115](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/115)), R10 ([#111](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/111)), публікація образів і бонуси Lab 10 ([#124](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/124)).
- **Артем Бутирін (@artbutyrin), Documentation Lead.** TeamCharter, історії US-007…US-014, HLD і ADR ([#11](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/11), [#20](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/20), [#37](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/37)), Swagger на GitHub Pages ([#52](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/52)), стратегія тестування ([#70](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/70)). React-клієнт ([#59](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/59), [#79](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/79), [#118](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/118)), підписки ([#89](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/89)), реліз v1.0.1 ([#105](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/105)), R5 ([#108](https://github.com/ukma-fin-ssdm-2026/b2b-saas-ai-sloppers/pull/108)).

Описано власноруч, оформлено за допомогою Claude.