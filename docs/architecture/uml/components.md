# Діаграма компонентів

Файл для здачі Lab 3: **[components.puml](components.puml)**.

Рендер: розширення PlantUML у IDE або [plantuml.com](https://www.plantuml.com/plantuml).

```plantuml
@startuml Lab3_Component_Diagram
title Community Events Service — діаграма компонентів (Lab 3)

left to right direction
skinparam shadowing false
skinparam nodesep 40
skinparam ranksep 50
skinparam packageStyle rectangle
skinparam defaultFontSize 13
skinparam component {
  BackgroundColor<<semester>> #FFF8DC
  BackgroundColor<<data>> #E6F3FF
  BackgroundColor<<external>> #FFFFFF
  BackgroundColor<<future>> #F0F0F0
  BorderColor #333333
}

actor "Користувач" as User

rectangle "Семестр (клієнт–сервер)" {
  component "React Web Client" as Client <<semester>>

  rectangle "Community Events Service\n(наш мікросервіс домену)" {
    component "API Controllers\n(REST / JSON)" as Api <<semester>>
    component "Auth Module\nреєстрація, JWT, ролі" as Auth <<semester>>
    component "Organizations Module" as Orgs <<semester>>
    component "Events & Moderation" as Events <<semester>>
    component "Bulletin Board" as Board <<semester>>
    component "User Moderation\nскарги, бани, автофільтр" as Mod <<semester>>
    component "Scraper Worker\n(cron)" as Scraper <<semester>>
    component "Calendar Export\n.ics / Google link" as Cal <<semester>>
  }

  database "PostgreSQL" as DB <<data>>
}

cloud "Зовнішні (семестр)" {
  component "Instagram" as Social <<external>>
  component "Google Calendar" as GCal <<external>>
  component "Supabase Storage\n(картинки)" as Bucket <<external>>
  component "SMTP" as Smtp <<external>>
}

cloud "SmartUkma (майбутнє)" {
  component "account-server\nAuthZ" as Account <<future>>
  component "ui-constructor" as UICtor <<future>>
}

User --> Client : UI

Client --> Api : REST + JWT

Api --> Auth : IAuth
Api --> Orgs : IOrganizations
Api --> Events : IEvents
Api --> Board : IBoard
Api --> Mod : IModeration
Api --> Cal : ICalendar

Auth --> DB : SQL
Orgs --> DB : SQL
Events --> DB : SQL
Board --> DB : SQL
Mod --> DB : SQL
Scraper --> DB : SQL

Scraper --> Social : HTTP scrape
Orgs --> Bucket : логотипи
Events --> Bucket : постери
Auth --> Smtp : коди підтвердження
Events --> Smtp : анонси підписникам
Events ..> Scraper : створює\nчернетки подій
Cal --> GCal : deep link / .ics
Board ..> Mod : ModerationGate
Mod ..> Board : ModeratedContent

Account ..> Auth : майбутня\nзаміна AuthZ
UICtor ..> Client : майбутній\nрендер UI

legend right
  |= stereotype |= значення |
  | <<semester>> | реалізуємо зараз |
  | <<data>> | сховище |
  | <<external>> | зовнішні сервіси |
  | <<future>> | поза обсягом семестру |
endlegend

@enduml
```

## Що змінено для читабельності

- Прибрано «lollipop»-інтерфейси в один ряд (вони наїжджали підписами).
- Інтерфейси показані **підписами на стрілках** (`IAuth`, `IOrganizations`, …).
- `left to right direction` + більші `nodesep` / `ranksep`.

Детальний опис контрактів — у [high-level-design.md](../high-level-design.md) §4.

## Використання ШІ

Переробка layout діаграми для читабельності; зміст компонентів той самий.