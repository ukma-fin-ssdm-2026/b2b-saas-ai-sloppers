# Frontend | web-src

## Вимоги

- **Node.js** 20+
- npm 10+
- Запущений **backend** на `http://localhost:8080` (див. кореневий [README](../README.md): `docker compose up --build`)

## Запуск

```bash
cd web-src
npm install
npm run dev
```

- http://localhost:5173

Vite проксує `/api` -> `http://localhost:8080`, тож у коді використовуються відносні URL на кшталт `/api/v1/organizations`

**Без бекенда сторінка покаже помилку завантаження списку**

Зібрану версію (nginx, без hot reload) можна підняти з кореня репозиторію: `docker compose up --build`, адреса http://localhost:3000. Образ описано в [`Dockerfile`](Dockerfile), конфіг nginx — шаблон [`docker/default.conf.template`](docker/default.conf.template): DNS-сервер і адресу backend (`BACKEND_UPSTREAM_HOST`, у compose `backend`, у Kubernetes `backend.default.svc.cluster.local`) nginx бере зі змінних оточення під час старту контейнера.

## Скрипти

| Команда              | Опис                                         |
| -------------------- | -------------------------------------------- |
| `npm run dev`        | dev-сервер Vite                              |
| `npm run build`      | TypeScript + production-білд у `dist/`       |
| `npm run preview`    | прев’ю зібраного білду                       |
| `npm test`           | модульні тести (Vitest), як `./mvnw test`    |
| `npm run test:coverage` | тести + покриття (поріг рядків 5%)        |
| `npm run lint`       | лінтер                                       |

Тести лежать поруч із кодом (`*.test.ts(x)`): `auth`, `api/client`, `utils/datetime`. Фікстури — `src/test/support/testFixtures.ts` (аналог бекенд `TestFixtures`).

## Маршрути

| Шлях | Опис |
|------|------|
| `/organizations`, `/organizations/:id` | Публічний каталог / профіль |
| `/events`, `/events/:id` | Дайджест / деталі + календар |
| `/login` | Вхід через @ukma.edu.ua (JWT) |
| `/register`, `/verify` | Реєстрація + код підтвердження |
| `/admin/*` | Адмін: org CRUD/logo + кабінет подій |
| `/board/*` | Дошка оголошень (лише JWT): список, створення, відгуки |
| `/profile` | Ім’я / прізвище |
| `/password-reset` | Скидання пароля |

Вхід — лише зареєстрований `@ukma.edu.ua` з JWT від бекенду. При `401` з API — сесія скидається й редірект на `/login`.

## Структура

```
web-src/
├── src/
│   ├── api/              # HTTP-клієнт + org/events/calendar
│   ├── auth/             # JWT-сесія, RequireAuth
│   ├── components/
│   ├── pages/            # public
│   ├── types/
│   ├── App.tsx
│   └── main.tsx
├── .env.example
├── vite.config.ts
└── package.json
```
