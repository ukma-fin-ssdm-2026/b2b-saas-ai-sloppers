# Матриця простежуваності вимог (RTM)

Матриця пов'язує користувацькі історії, функціональні вимоги, NFR
і тест-кейси. Вона відповідає на два питання:

- **Прямий напрямок:** чи має кожна історія відповідні вимоги та тести?
- **Зворотний напрямок:** чи покрита кожна вимога хоча б однією історією й тестом?

## Джерела

| Артефакт               | Файл                                                             | ID        |
| ---------------------- | ---------------------------------------------------------------- | --------- |
| Користувацькі історії  | [user-stories.md](user-stories.md)                               | `US-###`  |
| Функціональні вимоги   | [requirements.md](requirements.md), розділ FR                    | `FR-###`  |
| Нефункціональні вимоги | [requirements.md](requirements.md), розділ NFR                   | `NFR-###` |
| Тест-кейси             | цей файл, розділ 4                                               | `TC-###`  |

Тест-кейси описані як наміри перевірки. Стовпець «Тести» в розділі 4 показує, яким
рядком [тест-плану](../validation/test-plan.md) закрито TC (`П-№`), стан і автотест, якщо він уже є:
✅ — автотест у `main`, 🟡 — функція є, тесту ще немає, ⏳ — функції ще немає в `main`.

---

## 1. Прямий напрямок: US → FR → NFR → тести

| US     | Тип | Коротко                                  | FR                                     | NFR                          | Тест-кейси             |
| ------ | --- | ---------------------------------------- | -------------------------------------- | ---------------------------- | ---------------------- |
| US-001 | FR  | Реєстрація з поштою @ukma.edu.ua         | FR-001, FR-002, FR-003, FR-004         | NFR-008, NFR-010             | TC-001, TC-002, TC-003 |
| US-002 | FR  | Перегляд подій без реєстрації            | FR-007, FR-038, FR-039, FR-040         | NFR-001, NFR-002             | TC-004, TC-005, TC-006 |
| US-003 | FR  | Експорт події в календар                 | FR-041, FR-042                         | NFR-011                      | TC-007, TC-008, TC-009 |
| US-004 | FR  | Пошук організацій                        | FR-017, FR-018, FR-019, FR-020         | NFR-001, NFR-002             | TC-010, TC-011         |
| US-005 | FR  | Створення організації з головою          | FR-008, FR-011, FR-014                 | NFR-006                      | TC-012, TC-013, TC-014 |
| US-006 | FR  | Керування головами організації           | FR-009, FR-010, FR-011, FR-013         | NFR-006                      | TC-015, TC-016, TC-017 |
| US-007 | FR  | Підключення Instagram-джерела            | FR-021, FR-022, FR-023                 | NFR-007, NFR-010             | TC-018, TC-019         |
| US-008 | FR  | Автоматичний збір подій без дублікатів   | FR-024, FR-025, FR-026, FR-027, FR-030 | NFR-005, NFR-007, NFR-013    | TC-020, TC-021, TC-022 |
| US-009 | FR  | Модерація спаршених подій                | FR-030, FR-033, FR-034, FR-035         | NFR-013                      | TC-023, TC-024, TC-025 |
| US-010 | FR  | Автопублікація подій                     | FR-029, FR-031, FR-032, FR-036         | NFR-005, NFR-013             | TC-026, TC-027         |
| US-011 | FR  | Створення оголошення                     | FR-043, FR-044, FR-045                 | NFR-001, NFR-009             | TC-028, TC-029, TC-030 |
| US-012 | FR  | Відгук на оголошення та обмін контактами | FR-046, FR-047, FR-048, FR-049         | NFR-009                      | TC-031, TC-032, TC-033 |
| US-013 | FR  | Автоматичне закриття оголошення          | FR-050, FR-051, FR-052                 | NFR-006, NFR-009             | TC-034, TC-035, TC-036 |
| US-014 | FR  | Блокування порушника                     | FR-054, FR-055, FR-056, FR-057         | — (див. розділ 3, прогалина) | TC-037, TC-038, TC-039 |

**Наскрізні вимоги.** Вони стосуються всіх історій, тому не дублюються в кожному рядку:

| Вимога  | Про що                                                | Де перевіряється               |
| ------- | ----------------------------------------------------- | ------------------------------ |
| FR-005  | Перевірка ролі для кожного захищеного запиту          | TC-014, TC-017, TC-019, TC-025 |
| FR-006  | Права голови обмежені його організацією               | TC-017, TC-019, TC-025         |
| NFR-003 | Доступність сервісу ≥ 99%                             | TC-040                         |
| NFR-004 | Відмовостійкість бази даних                           | TC-041                         |
| NFR-012 | Готовність API до інтеграції зі SmartUkma (OpenAPI 3) | TC-042                         |

---

## 2. Зворотний напрямок: покриття FR історіями

| FR                             | Покрито історією                          | Статус               |
| ------------------------------ | ----------------------------------------- | -------------------- |
| FR-001 – FR-004                | US-001                                    | ✅                   |
| FR-065                         | US-001 (доповнення: відновлення доступу)  | ✅                   |
| FR-069                         | наскрізна: US-011, US-012, US-001         | ✅                   |
| FR-005, FR-006                 | наскрізні: US-005, US-006, US-007, US-009 | ✅                   |
| FR-007                         | US-002                                    | ✅                   |
| FR-008                         | US-005                                    | ✅                   |
| FR-009, FR-010, FR-011, FR-013 | US-006                                    | ✅                   |
| FR-012                         | —                                         | ⚠️ (Середній)         |
| FR-014                         | US-005                                    | ✅                   |
| FR-015, FR-016                 | —                                         | ⚠️ (Середній, Високий)   |
| FR-017 – FR-020                | US-004                                    | ✅                   |
| FR-021 – FR-023                | US-007                                    | ✅                   |
| FR-024 – FR-027                | US-008                                    | ✅                   |
| FR-028                         | —                                         | ⚠️ (Низький)          |
| FR-029, FR-031, FR-032, FR-036 | US-010                                    | ✅                   |
| FR-030                         | US-008, US-009                            | ✅                   |
| FR-033 – FR-035                | US-009                                    | ✅                   |
| FR-037                         | —                                         | ⚠️ (Середній)         |
| FR-038 – FR-040                | US-002                                    | ✅                   |
| FR-041, FR-042                 | US-003                                    | ✅                   |
| FR-043 – FR-045                | US-011                                    | ✅                   |
| FR-046 – FR-049                | US-012                                    | ✅                   |
| FR-050 – FR-052                | US-013                                    | ✅                   |
| FR-053                         | —                                         | ⚠️ (Низький)          |
| FR-054 – FR-057                | US-014                                    | ✅                   |
| FR-058 – FR-060                | —                                         | ⚠️ (Середній, Низький)  |
| FR-061 – FR-064                | —                                         | ⚠️ (Низький)          |
| FR-066 – FR-068                | —                                         | поза обсягом        |

**Знайдені розбіжності:**

1. **FR-016** (голова редагує профіль своєї організації) має пріоритет Високий, але не
   покритий жодною історією. Потрібна окрема історія.
2. ~~**FR-021 суперечить FR-067.**~~ **Закрито:** FR-021 і критерії US-007 звужено
   до Instagram, FR-067 (джерела, крім Instagram — поза обсягом) без змін
   (OQ-001 у [requirements.md](requirements.md)).
3. **FR-037** (створення події вручну) — Середній, теж без історії. Це запасний шлях,
   якщо парсер не спрацює, тож історія бажана.
4. **FR-015** (архівування організації) згадується в критеріях US-002 і US-004
   («архівовані не показуються»), але саму дію ніхто не виконує в жодній історії.
5. **FR-012** (Global Admin замінює останнього голову одним запитом) — Середній, історії
   немає. За змістом належить до US-006, але та описує лише дії голови, не адміна.
6. **FR-058 – FR-060** (автофільтр, обмеження частоти, автоблокування) за змістом є
   продовженням US-014, але в її критеріях не згадані.
7. **FR-061 – FR-064** (рейтинги) — Низький, історій немає. Вимоги реалізовано (міграція V9,
   пакет `rating`), тож у обсязі вони лишаються — бракує саме історії користувача.

---

## 3. Зворотний напрямок: покриття NFR

| NFR     | Категорія ISO 25010    | Стосується             | Тест-кейси             |
| ------- | ---------------------- | ---------------------- | ---------------------- |
| NFR-001 | Performance efficiency | US-002, US-004, US-011 | TC-043                 |
| NFR-002 | Performance efficiency | US-002, US-004         | TC-044                 |
| NFR-003 | Reliability            | наскрізна              | TC-040                 |
| NFR-004 | Reliability            | наскрізна              | TC-041                 |
| NFR-005 | Reliability            | US-008, US-010         | TC-021, TC-022         |
| NFR-006 | Reliability            | US-005, US-006, US-013 | TC-016, TC-034         |
| NFR-007 | Reliability            | US-007, US-008         | TC-045                 |
| NFR-008 | Security               | US-001                 | TC-046                 |
| NFR-009 | Security               | US-011, US-012, US-013 | TC-030, TC-033, TC-036 |
| NFR-010 | Security               | US-001, US-007         | TC-047                 |
| NFR-011 | Compatibility          | US-003                 | TC-008, TC-009         |
| NFR-012 | Compatibility          | наскрізна              | TC-042                 |
| NFR-013 | Functional suitability | US-008, US-009, US-010 | TC-020                 |

**Знайдені розбіжності:**

1. **US-014 (блокування порушника) не має жодної NFR.** Модерація напряму пов'язана
   з безпекою: варто додати вимогу про обмеження частоти дій (FR-059) або про час
   реакції на скаргу.
2. **NFR-005 посилається на FR-025 і FR-026, а NFR-007 — на FR-023 і FR-028.**
   FR-028 при цьому не покритий жодною історією, тобто нефункціональна
   вимога спирається на функцію, якої ніхто не замовляв.
3. **Категорій ISO 25010 п'ять** (Performance efficiency, Reliability, Security,
   Compatibility, Functional suitability) — вимогу лабораторної про мінімум три
   виконано.

---

## 4. Тест-кейси

| TC | Перевіряє | Опис | Тести |
| --- | --- | --- | --- |
| TC-001 | US-001, FR-001, FR-002 | Реєстрація з поштою `@ukma.edu.ua` створює неактивний акаунт і надсилає код | П-1 ⏳ |
| TC-002 | US-001, FR-001 | Реєстрація з доменом `@gmail.com` відхиляється з поясненням | П-1 ⏳ |
| TC-003 | US-001, FR-003, FR-004 | Код після 15 хвилин або 5 невдалих спроб недійсний; новий код активує акаунт | П-2 ⏳ |
| TC-004 | US-002, FR-007, FR-038 | Каталог подій доступний без токена, показує лише майбутні опубліковані події | П-10 ✅ `EventServiceTest.Digest#onlyPublishedUpcomingSortedByStart`, `#boundariesAreInclusiveLowerExclusiveUpper`, `#pastFromIsClampedToNow` |
| TC-005 | US-002, FR-039 | Комбінований фільтр за організацією, тегом і датами повертає коректну вибірку | П-10 ✅ `EventServiceTest.Digest#filtersByOrganization`, `#combinesTagWithOrganizationAndDates`, `InMemoryEventRepositoryTest#filtersByOrganizationTag`, `JdbcEventRepositoryTest#findPublishedBetweenBounds`, `#nullFiltersMeanNoFilter`, `OrganizationFlowIntegrationTest#eventsFilteredByOrganizationTag` |
| TC-006 | US-002, FR-030, FR-015 | Події «На модерації», «Відхилено» та події архівованих організацій не повертаються | П-10 ✅ `EventServiceTest#getPublishedHidesPendingEvent`, `#getPublishedHidesArchivedOrganizationEvent`, `Digest#hidesEventsOfArchivedOrganizations`, `OrganizationFlowIntegrationTest#archiveLifecycle` |
| TC-007 | US-003, FR-041 | Google Calendar deep link містить назву, час, локацію й опис події | П-11 🟡 |
| TC-008 | US-003, FR-042, NFR-011 | Файл `.ics` відповідає RFC 5545 та імпортується в Google Calendar і Apple Calendar | П-11 🟡 |
| TC-009 | US-003, NFR-011 | Час події коректний для Europe/Kyiv, зокрема на датах переходу на літній час | П-11 🟡 |
| TC-010 | US-004, FR-018 | Пошук «дебати» знаходить «Дебатний клуб» (інша словоформа) | П-9 ✅ `OrganizationSearchTest`, `OrganizationServiceTest.ListOrganizations#searchIgnoresWordForms`, `#searchMatchesDescriptionAndTags`, `OrganizationFlowIntegrationTest#searchByWordFormAndDescription` |
| TC-011 | US-004, FR-017, FR-019 | Пагінація по 20 і фільтр за тегом працюють разом | П-9 ✅ `InMemoryOrganizationRepositoryTest#paginationBeyondSeedData`, `OrganizationServiceTest.ListOrganizations#filtersByTagCombinedWithSearch`, `OrganizationTagsTest`, `JdbcOrganizationRepositoryTest`, `OrganizationFlowIntegrationTest#tagsAndFilter` |
| TC-012 | US-005, FR-014, FR-011 | Створення організації без голови відхиляється | П-5 ⏳ |
| TC-013 | US-005, FR-014 | Друга організація з тією самою назвою не створюється | П-5 ✅ `OrganizationServiceTest.Create#duplicateSlugIsRejected` |
| TC-014 | US-005, FR-005 | Користувач без ролі Global Admin отримує 403 при створенні організації | П-4 ⏳ |
| TC-015 | US-006, FR-009, FR-010 | Голова призначає й знімає іншого голову своєї організації | П-6 ⏳ |
| TC-016 | US-006, FR-011, NFR-006 | 100 паралельних запитів на зняття голів: останній голова лишається | П-8 ⏳ |
| TC-017 | US-006, FR-006 | Голова не може змінювати ролі в чужій організації (403) | П-7 ⏳ |
| TC-018 | US-007, FR-021 | Джерело з непідтримуваним типом або особистим акаунтом відхиляється | частково ✅ `InstagramAccountTest`, `SourceServiceTest#rejectsOtherTypes`, `SourceFlowIntegrationTest#rejectsWithExplanation` (тип і посилання не на Instagram-профіль); особистий акаунт видно лише під час збору — ⏳ разом зі скрейпером (`lastRunStatus = FAILED`) |
| TC-019 | US-007, FR-006 | Голова не бачить і не змінює джерела чужої організації (403) | ✅ `SourceFlowIntegrationTest#onlyHeadsOfThisOrganization`, `SourceServiceTest#foreignSourceIsNotFound` |
| TC-020 | US-008, FR-024, NFR-013 | На еталонному наборі з ≥ 30 анонсів назва й дата/час розпізнані у ≥ 80% випадків | поза планом: парсинг постів поза обсягом |
| TC-021 | US-008, FR-025, NFR-005 | Повторна обробка того самого поста не створює другу подію | П-12 ✅ `EventServiceTest.Ingest#duplicatePostIsSkipped`, `DedupKeyTest` |
| TC-022 | US-008, FR-026, NFR-005 | Паралельний запуск скрейпера на тих самих постах дає 0 дублікатів | П-13 🟡 (БД-рівень) |
| TC-023 | US-009, FR-030, FR-033 | Спаршена подія потрапляє в чергу «На модерації» й невидима публічно | П-14 ✅ `EventServiceTest.Ingest#statusDependsOnAutoPublish` (false) |
| TC-024 | US-009, FR-034, FR-035 | Голова редагує та схвалює подію; вона з'являється в каталозі | П-15 ✅ `EventServiceTest.Moderation#approvePendingSavesPublished`, `#rejectPublishedIsConflict`, `EventTest` |
| TC-025 | US-009, FR-006 | Голова іншої організації не бачить чужої черги модерації (403) | П-16 ⏳ |
| TC-026 | US-010, FR-031 | З увімкненою автопублікацією подія з розпізнаними полями публікується одразу | П-14 ✅ `EventServiceTest.Ingest#statusDependsOnAutoPublish` (true) |
| TC-027 | US-010, FR-031, FR-032 | Подія без розпізнаної дати йде на модерацію навіть при автопублікації | поза планом: `ScrapedEvent` не приймає подію без дати |
| TC-028 | US-011, FR-043 | Оголошення створюється з усіма обов'язковими полями | П-17 ✅ `BoardServiceTest.Create#createsActiveAdvert`, `BoardFlowIntegrationTest#fullFlowKeepsContactPrivate` |
| TC-029 | US-011, FR-044 | Оголошення без контакту або з дедлайном у минулому відхиляється | П-17 ✅ `BoardServiceTest.Create#rejectsPastDeadline`, `BoardFlowIntegrationTest#createValidation`, `#guestHasNoAccess` |
| TC-030 | US-011, FR-045, NFR-009 | Контакт автора відсутній у списку оголошень для всіх, крім автора | П-18 ✅ `BoardServiceTest.Listing#contactHiddenInListForOthers`, `BoardFlowIntegrationTest#fullFlowKeepsContactPrivate` |
| TC-031 | US-012, FR-046 | Повторний відгук і відгук на власне оголошення відхиляються | П-19 ✅ `BoardServiceTest.Replies#oneReplyOnSomeoneElsesAdvert`, `#rejectedCannotReplyAgain` |
| TC-032 | US-012, FR-047, FR-048 | Автор бачить відгуки й може підтвердити або відхилити кожен | П-19 ✅ `BoardServiceTest.Replies#onlyAuthorSeesReplies`, `#decisionsByAuthorOnly` |
| TC-033 | US-012, FR-049, NFR-009 | Контакт відкривається лише підтвердженому відгукувачу; в логах його немає | П-18 ✅ `BoardServiceTest.Replies#contactOnlyAfterConfirmation`, `AdvertTest#toStringHidesPersonalData`, `BoardFlowIntegrationTest#fullFlowKeepsContactPrivate` |
| TC-034 | US-013, FR-050, NFR-006 | Підтверджених відгуків не більше, ніж місць, навіть при паралельних запитах | П-20 ✅ `BoardServiceTest.Closing#closesWhenSlotsFilled`, `#concurrentConfirmationsNeverExceedSlots` (100 потоків, in-memory), `BoardConcurrencyPostgresTest` (4 «поди», PostgreSQL, `FOR UPDATE`) |
| TC-035 | US-013, FR-050 | Після дедлайну оголошення закривається протягом 1 години | П-21 ✅ `BoardServiceTest.Closing#closeExpiredAfterDeadline`, `Listing#expiredShownAsClosed`, `BoardSchedulerTest` |
| TC-036 | US-013, FR-052, NFR-009 | Відгук на закрите оголошення відхиляється; підтверджені зберігають контакт | П-21 ✅ `BoardServiceTest.Closing#confirmedKeepContactAfterClose`, `#closeAndDeleteByAuthorOnly`, `BoardFlowIntegrationTest#fullFlowKeepsContactPrivate` |
| TC-037 | US-014, FR-056, FR-057 | Скарга створюється; Global Admin бачить її та видаляє контент | ✅ `ModerationServiceTest.Complaints`, `.Queue#resolveRemovesAdvert`, `#resolveRemovesReply`, `ModerationFlowIntegrationTest#complaintResolvedRemovesAdvert`, `JdbcModerationRepositoryTest` |
| TC-038 | US-014, FR-054, FR-055 | Заблокований користувач не може створювати оголошення й відгуки | П-22 ✅ `ModerationFlowIntegrationTest#banLocksTheAccountOut` (403 `ACCOUNT_BLOCKED`), `ModerationServiceTest.Hiding#hiddenFromOthers` |
| TC-039 | US-014, FR-054 | Після завершення строку блокування обмеження знімаються автоматично | П-22 ✅ `ModerationServiceTest.Banning#schedulerLiftsExpired`, `Hiding#expiredBanHidesNothing`, `AutoBan#autoBanExpires`, `ModerationSchedulerTest` |
| TC-040 | NFR-003 | Моніторинг `/actuator/health`: доступність ≥ 99% за місяць | поза планом: після деплою в Minikube |
| TC-041 | NFR-004 | Вимкнення основного пода PostgreSQL: відновлення роботи ≤ 30 с | ⏳ ручний запуск у Minikube: `infra/helpers/db-failover-test.sh` |
| TC-042 | NFR-012 | Специфікація OpenAPI 3 генерується, формат помилок єдиний | П-23 ✅ `api-docs.yml` |
| TC-043 | NFR-001 | Навантажувальний тест читальних ендпоінтів: p95 ≤ 500 мс при 50 користувачах | поза планом: після деплою в Minikube |
| TC-044 | NFR-002 | 100 одночасних користувачів протягом 5 хвилин: частка 5xx < 1% | поза планом: після деплою в Minikube |
| TC-045 | NFR-007 | «Зламане» джерело: до 3 повторних спроб, інші джерела опрацьовано | поза планом: скрейпер |
| TC-046 | NFR-008 | У базі зберігається хеш пароля; у логах і відповідях API пароля немає | П-3 ⏳ |
| TC-047 | NFR-010 | HTTPS із TLS ≥ 1.2, токен діє ≤ 60 хв, секрети відсутні в репозиторії | поза планом: після деплою в Minikube |
| TC-048 | FR-065, FR-003 | Скидання пароля: код на пошту, новий пароль діє, старий ні; невідома пошта не розкривається; строк і спроби коду | ✅ `RegistrationServiceTest#resetsPasswordWithCode`, `#resetForUnknownOrBlockedEmail`, `#resetCodeHasAttemptsAndTtl`, `#resetRequestCooldown`, `#resetActivatesPendingAccount`, `AuthFlowIntegrationTest#passwordReset` |
| TC-049 | FR-069 | Ім'я та прізвище: задаються при реєстрації чи через `PATCH /auth/me`, валідуються; інші бачать їх в оголошенні, відгуках, списку голів і журналі ролей | ✅ `NamesTest`, `RegistrationServiceTest#registersWithOptionalNames`, `AuthFlowIntegrationTest#namesAreVisibleToOthers`, `BoardFlowIntegrationTest#namesInsteadOfIds` |
| TC-050 | FR-015 | Архівує лише Global Admin; архівована організація зникає з каталогу й пошуку, профіль — 404 для всіх, крім адміна й голів; нові події й підписка → 409; повернення з архіву відновлює все | ✅ `OrganizationServiceTest.Archive`, `EventServiceTest#approveInArchivedOrganizationIsConflict`, `Ingest#archivedOrganizationIsSkipped`, `JdbcOrganizationRepositoryTest#archiveRoundTrip`, `OrganizationFlowIntegrationTest#archiveLifecycle` |

---

## Використання ШІ

Оформлення документа — за допомогою Claude Code (Anthropic); Перевірено і вигадане людиною :)