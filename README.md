# rsz-pz25 — MovieStore

Навчальний інтернет-магазин фільмів (практичне заняття 2.5 — складні запити, пагінація і пошук;
лише backend). Продовження проєкту з Модуля 1 і занять 2.1–2.4: фільми (`Movie`) і рецензії (`Review`)
у **PostgreSQL** (міграції Liquibase, пагінація й сортування, фільтри, VIEW і функція, повнотекстовий
пошук, pgvector) і коментарі в **MongoDB**. На цьому занятті додано:

- **тести репозиторію на `@DataJpaTest`** проти справжнього PostgreSQL (Testcontainers) — пагінація,
  фільтри, FTS (пошук за словом і **релевантність**), VIEW, функція, pgvector;
- **проблему N+1 і її виправлення**: лінивий зв'язок `Review → Movie` (назва фільму в картці рецензії),
  N+1 у логах SQL і `@EntityGraph`, що прибирає його до одного запиту.

**Стек:** Spring Boot 3.4.13, Java 21, Maven, Spring Data JPA (Hibernate), PostgreSQL 16 + pgvector,
Spring Data MongoDB (MongoDB 7), Liquibase, Testcontainers.

## Структура

Пакет `com.ua.moviestore`, багатошарова архітектура з інтерфейсами на межах шарів:

- `domain` — JPA-сутності `Movie`, `Review` (таблиці `movies`, `reviews`; `Review` має лінивий зв'язок
  `@ManyToOne` на `Movie` лише для читання) і документ MongoDB `Comment` (колекція `comments`)
- `repository` — доменні інтерфейси `MovieRepository` / `ReviewRepository`;
  in-memory реалізації лишились у коді як ілюстрація DIP (див. примітку нижче)
- `repository/jpa` — Spring Data репозиторії `MovieJpaRepository` / `ReviewJpaRepository`
  і адаптери `JpaMovieRepositoryAdapter` / `JpaReviewRepositoryAdapter` (`@Primary`),
  що реалізують доменні інтерфейси
- `repository/mongo` — Spring Data репозиторій `CommentMongoRepository` (`MongoRepository`) і адаптер
  `MongoCommentRepositoryAdapter`, що реалізує доменний `CommentRepository`
- `service` — `MovieService` / `ReviewService` / `CommentService` + реалізації,
  маппери `MovieMapper` / `ReviewMapper` / `CommentMapper`
- `service/Pages` — спільне для пагінованих методів: перевірка `?sort=` і мапінг `Page<T>` → `PageDto`
- `web` — `MovieController`, `ReviewController`, `CommentController` (`/api/movies/{id}/comments`);
  DTO `...CardDto` / `...DetailDto` / `CommentDto` (вихідні),
  `...Request` (вхідні, без `id`, з правилами валідації), `PageDto` (сторінка переліку),
  `MovieReviewRatingDto` (результат збереженої функції)
- `web` — `GlobalExceptionHandler` (`@RestControllerAdvice`) і `ErrorResponse` — єдиний формат помилок
- `exception` — `MovieNotFoundException`, `ReviewNotFoundException`, `CommentNotFoundException` (`404`),
  `InvalidSortException` (`400`)
- `resources/db/changelog` — міграції Liquibase (див. нижче)

Java-сидери (`MovieSeeder`, `ReviewSeeder`) прибрано: стартові дані тепер створює міграція,
тож у них єдине джерело.

**Про in-memory реалізації.** `InMemoryMovieRepository` / `InMemoryReviewRepository` з Модуля 1 позначено
`@Profile("inmemory")`, щоб вони не конфліктували з JPA-адаптерами (як радить заняття 2.1). Але JPA-адаптери
мають `@Primary` без профілю, тож навіть із профілем `inmemory` Spring інжектить JPA-реалізацію (так само
в еталоні курсу) — профіль лише створює додаткові біни. Тобто in-memory код лишився ілюстрацією того, що
сервіс залежить від інтерфейсу, а не робочим режимом. Він і спрощений: сортування сторінок лише за `id`;
VIEW, збережена функція, FTS і pgvector є тільки в PostgreSQL (`UnsupportedOperationException`); in-memory
реалізації `CommentRepository` немає зовсім. Щоб профіль справді перемикав сховище, JPA-адаптерам потрібен
`@Profile("!inmemory")`, а коментарям — власна in-memory реалізація.

## Запуск

### Усе через Docker Compose

```bash
docker compose up -d --build   # PostgreSQL + MongoDB + застосунок на http://localhost:8080
docker compose logs -f moviestore
docker compose down            # зупинити (томи з даними лишаються)
docker compose down -v         # зупинити й видалити дані
```

`docker-compose.yml` піднімає три сервіси:
- `postgres` — `pgvector/pgvector:pg16` (PostgreSQL 16 з розширенням pgvector; у `postgres:16-alpine`
  його немає), БД/користувач/пароль `moviestore`, том `moviestore-pgdata`, healthcheck `pg_isready`.
  Образ зібраний на Debian, а курс застерігає, що Debian-образи можуть відхиляти стару назву часового
  поясу `Europe/Kiev`, яку JDBC-драйвер передає з налаштувань JVM. На машині з поясом `Europe/Kiev` усе
  працює (перевірено: застосунок у контейнері має пояс UTC, а тести з Testcontainers зелені). Якщо ж
  з'явиться помилка `invalid value for parameter "TimeZone"`, запускайте JVM з `-Duser.timezone=UTC`
  (або `Europe/Kyiv`);
- `mongo` — `mongo:7`, порт 27017, том `moviestore-mongodata`, healthcheck `mongosh ... ping`;
- `moviestore` — застосунок; стартує лише коли обидві БД `healthy`, підключення через
  `SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/moviestore` і
  `SPRING_DATA_MONGODB_URI=mongodb://mongo:27017/moviestore`.

Під час старту застосунку Liquibase сам застосовує нові міграції — окремих команд не потрібно.

### Локально (для розробки)

```bash
docker compose up -d postgres mongo                            # лише БД: localhost:5432 і :27017
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw spring-boot:run
```

Налаштування — у `application.yml`; підключення перевизначається змінними `SPRING_DATASOURCE_*`.
OSIV вимкнено (`open-in-view: false`).

## Міграції Liquibase

Схему БД більше не генерує Hibernate. **Єдине джерело схеми — версіоновані файли змін** у
`src/main/resources/db/changelog`. Hibernate працює в режимі `ddl-auto: validate`: він нічого
не створює, а лише перевіряє на старті, що таблиці й колонки збігаються із сутностями
(інакше застосунок не стартує).

Чому не `ddl-auto: update` у проді: Hibernate не вміє перейменовувати колонки, переносити дані
чи видаляти зайве, а його зміни ніде не записані й не переглядаються. Міграції — це код:
вони лежать у Git, проходять рев'ю, застосовуються однаково на всіх середовищах і по черзі.

```
db/changelog/
├── db.changelog-master.yaml          головний файл — лише include решти по порядку
└── changes/
    ├── 001-create-movies.yaml        createTable movies
    ├── 002-create-reviews.yaml       createTable reviews + FK на movies (ON DELETE CASCADE) + індекс
    ├── 003-seed-movies.yaml          20 стартових фільмів (id 1–20) + RESTART WITH 21
    ├── 004-seed-reviews.yaml         7 стартових рецензій (id 1–7) + RESTART WITH 8
    ├── 005-seed-more-movies.yaml     другий seed: ще 3 фільми (id 21–23) + RESTART WITH 24
    ├── 006-top-rated-view-and-avg-function.yaml   VIEW top_rated_movies + FUNCTION avg_review_rating
    ├── 007-fts-search-vector.yaml    FTS: search_vector + GIN-індекс + тригер
    └── 008-pgvector-embedding.yaml   pgvector: embedding vector(14) + HNSW-індекс + тригер
```

- **changelog** — файл (або набір файлів) зі списком змін; **changeSet** — одна атомарна зміна
  з унікальною парою `id` + `author`.
- Seed-дані задано з явними `id`, тож наприкінці кожного seed-changeSet лічильник автоінкремента
  зсунуто на наступний вільний id (`ALTER TABLE ... ALTER COLUMN id RESTART WITH ...`) — інакше перший
  `POST` отримав би вже зайнятий id.
- **Зовнішній ключ** `fk_reviews_movie` з `ON DELETE CASCADE`: рецензія не може посилатися на
  неіснуючий фільм, а при видаленні фільму його рецензії видаляє сама БД
  (на 2.1 вони лишались «сиротами»).

### Службові таблиці

Liquibase веде дві таблиці:
- `DATABASECHANGELOG` — журнал застосованих changeSet'ів: `id`, `author`, `filename`, порядок
  (`orderexecuted`) і контрольна сума (`md5sum`). На кожному старті Liquibase звіряє changelog
  із журналом і застосовує **лише нові** changeSet'и;
- `DATABASECHANGELOGLOCK` — блокування: не дає двом екземплярам застосунку мігрувати схему одночасно.

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore \
  -c "SELECT id, author, filename, orderexecuted, md5sum FROM databasechangelog ORDER BY orderexecuted;"
```

```
          id          | author |                    filename                    | orderexecuted |               md5sum
----------------------+--------+------------------------------------------------+---------------+------------------------------------
 001-create-movies    | canek  | db/changelog/changes/001-create-movies.yaml    |             1 | 9:5e53535951770fec851313fa3410ea9d
 002-create-reviews   | canek  | db/changelog/changes/002-create-reviews.yaml   |             2 | 9:429531ed48e5cf026933c42e220ee96a
 003-seed-movies      | canek  | db/changelog/changes/003-seed-movies.yaml      |             3 | 9:39bdbbce517f7a802365a712c21b8009
 004-seed-reviews     | canek  | db/changelog/changes/004-seed-reviews.yaml     |             4 | 9:255d9fbe39fbd50ba97ded820873984f
 005-seed-more-movies | canek  | db/changelog/changes/005-seed-more-movies.yaml |             5 | 9:6f8d69eb1f41eddea873c3c29a25c0e5
(5 rows)
```

(Після заняття 2.3 у журналі ще два рядки — `006-create-top-rated-view` і
`006-create-avg-review-rating-function`: в одному файлі можна тримати кілька changeSet'ів.)

Перевірено: на чистій базі (`docker compose down -v` → `up`) у логах усі
`ChangeSet ... ran successfully`; повторний старт не застосовує жодного (усі вже в журналі).

### Що буде, якщо змінити вже застосований changeSet

Експеримент: у вже застосованому `005-seed-more-movies.yaml` змінено рейтинг одного фільму
(`6.9` → `7.0`) і застосунок перезапущено. Результат — **застосунок не стартує**:

```
liquibase.exception.ValidationFailedException: Validation Failed:
          db/changelog/changes/005-seed-more-movies.yaml::005-seed-more-movies::canek was: 9:6f8d69eb1f41eddea873c3c29a25c0e5 but is now: 9:09bf72c33ad85a9bf7ca743b276844d9
```

Чому так: для кожного застосованого changeSet Liquibase зберігає в `DATABASECHANGELOG` контрольну
суму його вмісту. На старті він рахує суму заново; якщо вона не збігається — значить, файл
змінили вже після того, як зміна потрапила в БД. Повторно застосувати змінений changeSet Liquibase
не може (дані вже вставлено), а мовчки проігнорувати — означало б, що БД і код розійшлися.
Тому він зупиняється з помилкою.

**Правило:** застосовані changeSet'и не редагують — лише додають нові. Щоб змінити рейтинг,
треба написати новий changeSet (напр. `006-...` з `update`). Після експерименту файл повернуто
до початкового стану, і застосунок знову стартує.

## Пагінація і сортування

`GET /api/movies/page` повертає одну сторінку переліку. Параметри сторінки Spring збирає в
`Pageable` автоматично (Spring Data web support):

| Параметр | Значення | За замовчуванням |
|---|---|---|
| `page` | номер сторінки, **з 0** | `0` |
| `size` | розмір сторінки (максимум 100 — `spring.data.web.pageable.max-page-size`) | `20` |
| `sort` | `поле,asc` або `поле,desc`; можна кілька: `?sort=rating,desc&sort=title,asc` | за `id` |

Підтримуються й фільтри переліку: `genre`, `minRating` (застосовуються до пагінації —
`totalElements` рахує лише відфільтровані записи).

Ланцюжок: контролер приймає `Pageable` → сервіс перевіряє поле сортування за білим списком
(`id, title, director, price, year, durationMinutes, genre, rating`; інакше `400`) → репозиторій
(`@Query` + `Pageable`) повертає Spring-тип `Page<Movie>` → сервіс мапить його у власний вузький
`PageDto<MovieCardDto>`. Назовні не віддаємо `Page` цілком — у нього багато службових полів.

**Стабільний порядок.** Сервіс завжди додає `id` останнім полем сортування (`Pages.withStableOrder`):
`?sort=price,desc` фактично виконується як `ORDER BY price DESC, id`, а без `?sort=` — `ORDER BY id`.
Без цього порядок рядків з однаковими значеннями (або взагалі без `ORDER BY`) у PostgreSQL не визначений,
і сусідні сторінки могли б повторювати одні записи й пропускати інші. Те саме — для `/top` і `/api/reviews/page`.

```bash
curl "http://localhost:8080/api/movies/page?size=3&sort=price,desc"
```

```json
{
  "content": [
    { "id": 20, "title": "Дюна: Частина друга", "director": "Дені Вільнев", "price": 229.00, "posterUrl": "/posters/dune-part-two.jpg", "rating": 8.5 },
    { "id": 2, "title": "Інтерстеллар", "director": "Крістофер Нолан", "price": 199.00, "posterUrl": "/posters/interstellar.jpg", "rating": 8.7 },
    { "id": 19, "title": "Володар перснів: Повернення короля", "director": "Пітер Джексон", "price": 199.00, "posterUrl": "/posters/lotr-return-of-the-king.jpg", "rating": 9.0 }
  ],
  "page": 0,
  "size": 3,
  "totalElements": 23,
  "totalPages": 8
}
```

Звичайний `GET /api/movies` (без пагінації) лишився як був.

**`Page` vs `Slice`.** `Page<T>` знає загальну кількість елементів і сторінок — для цього Spring Data
робить додатковий `count`-запит. `Slice<T>` його не робить і знає лише, чи є наступний зріз
(`hasNext`) — легший для великих наборів і нескінченної прокрутки, але без `totalElements`/`totalPages`.
Нам потрібні номери сторінок, тому `Page`.

### Пагінація рецензій — похідний метод (derived query)

`GET /api/reviews/page?movieId=&page=&size=&sort=` — та сама пагінація для другої сутності.
Фільтр за фільмом зроблено **похідним методом**: Spring Data будує запит з імені методу, SQL писати
не треба:

```java
Page<Review> findByMovieId(Long movieId, Pageable pageable);   // WHERE movie_id = ? + LIMIT/OFFSET + count
```

Без `movieId` адаптер викликає вбудований `findAll(Pageable)`. Для фільмів фільтр зроблено
іншим способом — `@Query` (JPQL) з умовами `(:param IS NULL OR ...)`, бо там два необов'язкові
параметри. Поля сортування рецензій: `id, rating, createdAt, author, title`.

## VIEW і збережена функція

Обидва об'єкти створює міграція `006` — застосунок лише викликає їх нативними запитами
(`nativeQuery = true` — справжній SQL, а не JPQL).

**VIEW `top_rated_movies`** — збережений іменований запит «фільми з рейтингом ≥ 8», який читається
як таблиця. Даних не зберігає: кожне читання виконує запит до `movies`, тож зміни в `movies` видно
одразу. Колонки view збігаються з колонками `movies`, тому Hibernate мапить його рядки прямо на
сутність `Movie`, і далі працює звичайний маппер у картки.

```java
@Query(value = "SELECT * FROM top_rated_movies",
        countQuery = "SELECT count(*) FROM top_rated_movies",   // для Page нативному запиту потрібен окремий count
        nativeQuery = true)
Page<Movie> findTopRated(Pageable pageable);
```

`GET /api/movies/top` — пагінація поверх view; без `?sort=` спершу найвищий рейтинг
(`@PageableDefault(sort = "rating", direction = DESC)`). Запит нативний, тож Spring підставляє
поле сортування в `ORDER BY` як назву колонки — дозволено лише поля, що збігаються з колонками:
`id, title, price, rating` (напр. `year` — це колонка `release_year`, тому → `400`).

**FUNCTION `avg_review_rating(movie_id)`** — іменований код у БД, що повертає середню оцінку
рецензій фільму (округлену до 2 знаків; `NULL`, якщо рецензій немає):

```sql
CREATE OR REPLACE FUNCTION avg_review_rating(p_movie_id bigint)
RETURNS double precision LANGUAGE sql AS $$
  SELECT ROUND(AVG(rating)::numeric, 2)::double precision FROM reviews WHERE movie_id = p_movie_id;
$$;
```

```java
@Query(value = "SELECT avg_review_rating(:movieId)", nativeQuery = true)
Double averageReviewRating(@Param("movieId") Long movieId);
```

`GET /api/movies/{id}/average-review-rating` → `{ "movieId": 1, "averageReviewRating": 9.0 }`;
неіснуючий фільм → `404` (сервіс спершу перевіряє, що фільм є, і лише тоді викликає функцію).

Обидва changeSet'и мають блок `rollback` (`dropView` / `DROP FUNCTION`) — як відкотити зміну.

## Повнотекстовий пошук (FTS)

`GET /api/movies/search?q=...` шукає фільми за словами в назві, режисері, жанрі та описі.

**Чому не `LIKE`.** `LIKE '%нолан%'` шукає підрядок буква в букву: не розбиває текст на слова,
не ранжує за релевантністю і на великих таблицях повільний (`%` на початку не дає використати
звичайний індекс — повний перегляд таблиці). FTS працює зі словами й має свій індекс.

**Як влаштовано (міграція `007`):**
- `tsvector` — документ, розібраний на нормалізовані слова (лексеми) з позиціями:
  `to_tsvector('simple', 'Темний лицар')` → `'лицар':2 'темний':1`;
- колонка `search_vector` збирає документ з полів з **вагами**: назва — `A`, режисер і жанр — `B`,
  опис — `C` (`setweight`), тож збіг у назві ранжується вище, ніж в описі;
- **тригер** `BEFORE INSERT OR UPDATE` перераховує `search_vector`, коли змінюються ці поля, —
  застосунок про колонку не знає (у сутності `Movie` її немає, `validate` її не перевіряє);
- **GIN-індекс** (обернений: лексема → рядки, де вона є) робить `@@` швидким.

**Запит** (нативний, у `MovieJpaRepository`):

```sql
SELECT * FROM movies
WHERE search_vector @@ plainto_tsquery('simple', :q)                      -- @@ — «документ відповідає запиту»
ORDER BY ts_rank(search_vector, plainto_tsquery('simple', :q)) DESC, id   -- релевантність
LIMIT 50
```

- `plainto_tsquery` перетворює звичайний текст користувача на `tsquery`, з'єднуючи слова через AND:
  `нолан фантастика` → `'нолан' & 'фантастика'` (знайде «Інтерстеллар» і «Початок», а не всі фільми Нолана);
- регістр не важливий (`КОСМОС` = `космос`); порожній `q` → `[]`, без `q` → `400`;
- `'simple'` — без стемінгу, бо вбудованої конфігурації для української немає. Тому словоформи —
  різні слова: «карпатах» знайде «Тіні забутих предків» (в описі саме ця форма), а «Карпати» — ні.
  Повноцінний морфологічний пошук — словник Hunspell у Postgres або OpenSearch (заняття 3.1).

Пошук проходить через усі шари (DIP): контролер → `MovieService.search` → доменний
`MovieRepository.search` → JPA-адаптер → нативний запит. Маршрут `/search` оголошено перед `/{id}`.

Перевірка, що запит іде через GIN-індекс (на 23 рядках планувальник обирає повний перегляд,
тому для демонстрації його вимкнено в сесії):

```
SET enable_seqscan = off;
EXPLAIN SELECT id, title FROM movies WHERE search_vector @@ plainto_tsquery('simple', 'нолан');

 Bitmap Heap Scan on movies
   Recheck Cond: (search_vector @@ '''нолан'''::tsquery)
   ->  Bitmap Index Scan on idx_movies_search_vector
         Index Cond: (search_vector @@ '''нолан'''::tsquery)
```

## Коментарі в MongoDB

`GET / POST /api/movies/{id}/comments`, `PUT / DELETE /api/movies/{id}/comments/{commentId}` — короткі
реакції глядачів на фільм (автор, оцінка 1–5, текст). Зберігаються в колекції `comments` MongoDB:

```
{ _id: ObjectId('6b11a6d94da05771a7dbc44e'), movieId: Long('1'), author: 'Олена К.', rating: 5,
  text: 'Карпати як живі!', createdAt: ISODate('2026-12-03T17:28:57.036Z'),
  _class: 'com.ua.moviestore.domain.Comment' }
```

(`_class` — підказка про тип, яку додає Spring Data для десеріалізації.)

### Чому коментарі — у Mongo, а рецензії — у PostgreSQL

| | Рецензія (`Review`) — PostgreSQL | Коментар (`Comment`) — MongoDB |
|---|---|---|
| Що це | повна рецензія: заголовок, текст, оцінка 1–10 | коротка реакція, оцінка 1–5 |
| Зв'язки | зовнішній ключ на `movies` з каскадом | лише `movieId`, без зв'язків |
| Запити | агрегації в БД: функція `avg_review_rating`, view, JOIN | один шаблон: «коментарі фільму, найновіші спершу» |
| Обсяг і запис | помірний, кожна рецензія — цінні дані | багато дрібних записів, «записати й показати» |
| Схема | стабільна, перевіряється `validate` | гнучка: нові поля (реакції, «спойлер», відповіді) додаються без міграцій |

Коментар — самодостатній документ, який завжди читається цілком і разом з іншими коментарями того
самого фільму; JOIN-и й транзакції через кілька таблиць йому не потрібні. Це типовий випадок для
документної БД: легкий запис, гнучка структура, горизонтальне масштабування. Рецензії ж беруть
участь у реляційних запитах (агрегації, view, каскад), тож лишаються в Postgres. Використання
кількох різних сховищ під різні дані називають **polyglot persistence**.

### `@Document` і `MongoRepository`

- `@Document("comments")` — клас ↔ колекція; `@Id` типу `String` — `ObjectId`, який генерує Mongo;
- `@CompoundIndex(movieId: 1, createdAt: -1)` — індекс під основний запит (створюється автоматично,
  бо `spring.data.mongodb.auto-index-creation: true`);
- `CommentMongoRepository extends MongoRepository<Comment, String>` — похідні методи
  `findByMovieIdOrderByCreatedAtDesc`, `deleteByMovieId` (Spring Data будує запити Mongo з імені);
- як і для JPA, сервіс залежить від доменного `CommentRepository`, а `MongoCommentRepositoryAdapter`
  його реалізує — сервіс про Mongo не знає (DIP).

### Узгодженість між PostgreSQL і MongoDB

Зовнішнього ключа між двома різними БД немає, тож узгодженість забезпечує застосунок:
- **перед додаванням** (і читанням) коментарів `CommentService` перевіряє, що фільм існує в PostgreSQL,
  інакше `404` — коментар до неіснуючого фільму не потрапить у Mongo;
- **при видаленні фільму** `MovieService.delete` після видалення з Postgres видаляє і його коментарі з Mongo
  (`deleteByMovieId`); рецензії при цьому видаляє каскад самої Postgres;
- змінити чи видалити коментар можна лише через «свій» фільм: `PUT` / `DELETE /api/movies/2/comments/{id}`
  для коментаря фільму 1 → `404`;
- `PUT` змінює лише автора, оцінку й текст — `id`, `movieId` і `createdAt` лишаються.

Обмеження: спільної транзакції між Postgres і Mongo немає. Якщо збій станеться між видаленням фільму
й видаленням коментарів, у Mongo лишаться «сироти» — їх можна прибрати пізніше фоновим завданням
(у реальних системах для цього використовують outbox/події або періодичне прибирання).

## «Схожі фільми» на pgvector (оглядово)

`GET /api/movies/{id}/similar?limit=5` — фільми, найближчі до заданого (`limit` від 1 до 20, за
замовчуванням 5; неіснуючий фільм → `404`).

- розширення `vector` (pgvector) додає тип `vector(N)` і оператори відстані: `<->` — евклідова,
  `<=>` — косинусна; HNSW-індекс пришвидшує пошук найближчих;
- справжні ембединги дає ML-модель (з тексту/зображень); тут вектор **фіктивний** — його рахує сама БД
  тригером з ознак фільму (міграція `008`): жанр (one-hot, найбільша вага), рейтинг, рік, тривалість;
- запит: `ORDER BY m.embedding <-> target.embedding LIMIT :limit`.

Відстані до «Інтерстеллара» (`id=2`): «Дюна: Частина друга» `0.045`, «Початок» `0.048` (та сама
наукова фантастика й близький рейтинг), далі «Темний лицар» `1.415` (інший жанр).

FTS і pgvector — різні задачі: FTS шукає **за словами** (точний збіг лексем), векторний пошук —
**за схожістю змісту** (близькість векторів, навіть без спільних слів).

## Проблема N+1 і `@EntityGraph`

Картка рецензії містить назву фільму (`movieTitle`). Для цього `Review` має зв'язок із фільмом:

```java
@Column(name = "movie_id", nullable = false)
private Long movieId;                                   // запис — через id (як і раніше)

@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "movie_id", insertable = false, updatable = false)
private Movie movie;                                    // читання — лінивий зв'язок на ту саму колонку
```

Зв'язок лише для читання: створення й оновлення рецензії, як і раніше, йдуть через `movieId`
(міграції й сервіс не змінювались). Обидва поля посилаються на одну колонку, тому в `movieId`
назву `movie_id` задано явно — інакше Hibernate бачить два різні логічні імена однієї колонки
й не стартує (`DuplicateMappingException`).

### Як виникає N+1

`FetchType.LAZY` означає, що фільм не завантажується разом з рецензією — у полі `movie` лежить
проксі. Перший запит дістає лише рецензії (з `movie_id` як числом). Коли маппер кладе в картку
`review.getMovie().getTitle()`, Hibernate довантажує фільм **окремим** запитом — для кожного рядка.

Лог SQL для `GET /api/reviews` на стартових даних (7 рецензій до 6 різних фільмів), **до** виправлення
(профіль `sql-log`, списки колонок скорочено):

```
select r1_0.id,r1_0.author,r1_0.created_at,r1_0.movie_id,... from reviews r1_0 order by r1_0.id   ← 1 (список)
select m1_0.id,m1_0.description,...,m1_0.title,... from movies m1_0 where m1_0.id=?                ← +1 на фільм
select m1_0.id,m1_0.description,...,m1_0.title,... from movies m1_0 where m1_0.id=?
select m1_0.id,m1_0.description,...,m1_0.title,... from movies m1_0 where m1_0.id=?
select m1_0.id,m1_0.description,...,m1_0.title,... from movies m1_0 where m1_0.id=?
select m1_0.id,m1_0.description,...,m1_0.title,... from movies m1_0 where m1_0.id=?
select m1_0.id,m1_0.description,...,m1_0.title,... from movies m1_0 where m1_0.id=?
```

Разом **1 + 6 = 7** запитів. (Не 1 + 7: дві рецензії належать одному фільму, і вдруге Hibernate
бере його з контексту персистентності, а не з БД.) На сторінці зі 100 рецензій до різних фільмів
це було б 101 звернення до БД.

### Як прибрано

`@EntityGraph` на методах `ReviewJpaRepository` каже Hibernate завантажити зв'язок `movie`
**в тому самому запиті**:

```java
@Override
@EntityGraph(attributePaths = "movie")       // "movie" — назва ПОЛЯ в класі Review
List<Review> findAll(Sort sort);
// так само: findAll(Pageable), findByMovieIdOrderById, findByMovieId(Long, Pageable)
```

Той самий `GET /api/reviews` **після**:

```
select r1_0.id,r1_0.author,r1_0.created_at,m1_0.id,m1_0.description,...,m1_0.title,...
from reviews r1_0 left join movies m1_0 on m1_0.id=r1_0.movie_id order by r1_0.id
```

**Один** запит з `LEFT JOIN` — поле `movie` уже заповнене, маппер читає назву без звернень до БД.
`GET /api/reviews/page?size=3` дає 2 запити — `SELECT ... LEFT JOIN movies ... fetch first ? rows only`
і `select count(...)` для метаданих `Page`; це не N+1, кількість не залежить від розміру сторінки.

Альтернатива — `JOIN FETCH` у `@Query` (`SELECT r FROM Review r LEFT JOIN FETCH r.movie`), той самий
результат явним JPQL. `FetchType.EAGER` на зв'язку — не рішення: він тягне фільм завжди (навіть
там, де він не потрібен) і для списків усе одно може давати N+1.

Подивитися запити самостійно:

```bash
MOVIESTORE_PROFILES=sql-log docker compose up -d --build
curl -s http://localhost:8080/api/reviews > /dev/null
docker logs moviestore 2>&1 | grep org.hibernate.SQL
```

Профіль `sql-log` (`application-sql-log.yml`) вмикає логер `org.hibernate.SQL`; `docker-compose.yml`
передає значення змінної `MOVIESTORE_PROFILES` у `SPRING_PROFILES_ACTIVE` контейнера. Окрема змінна — щоб
`SPRING_PROFILES_ACTIVE`, випадково заданий у shell хоста, не змінив профіль застосунку в Docker.

Стан «до» виправлення в поточному коді профілем не відтворити (`@EntityGraph` уже стоїть) — його
показує збережений вище лог і тест `nPlusOne_plainQueryLoadsEachMovieWithSeparateStatement`, що рахує
запити для звичайного JPQL без графа.

## Тести репозиторію: `@DataJpaTest`

`MovieJpaRepositoryDataJpaTest` і `ReviewJpaRepositoryDataJpaTest` перевіряють **запити** на рівні БД,
не піднімаючи весь застосунок:

- **`@DataJpaTest`** — зріз JPA: у контексті лише репозиторії Spring Data, сутності, `DataSource`,
  Liquibase і `TestEntityManager`; контролерів, сервісів і Mongo немає — тому старт швидкий;
- за замовчуванням `@DataJpaTest` підміняє БД на вбудовану в пам'яті — **`@AutoConfigureTestDatabase(replace = NONE)`**
  це вимикає, і тести йдуть проти **справжнього PostgreSQL** з контейнера
  (`@Import(PostgresContainerConfiguration.class)`). Вбудована H2 тут не підійшла б узагалі:
  у ній немає `tsvector`, тригерів на plpgsql, VIEW з pgvector і т. ін.;
- кожен тест виконується в **транзакції, яка відкочується** наприкінці. `@BeforeEach` у тій самій
  транзакції очищає таблиці (`deleteAllInBatch`) — тест стартує з порожніх таблиць, сам створює дані
  через `TestEntityManager` і перевіряє лише їх; після відкату стартовий сід повертається;
- `em.flush()` після `persist` — щоб `INSERT` справді виконався і тригери заповнили `search_vector`
  та `embedding` до нативного запиту.

Що перевірено (на реальному Postgres): пагінація (25 записів, `size=10` → 10 у вмісті, `totalElements=25`,
3 сторінки), сортування з `Pageable`, необов'язкові фільтри `@Query` і похідний метод `findByGenreIgnoreCase...`;
FTS — знаходить **за словом, а не підрядком** («космічна» — так, «косм» — ні), кілька слів звужують результат,
**релевантність**: збіг у назві вище за збіг в описі, слово, що трапляється частіше, вище; після зміни назви
тригер оновлює вектор; VIEW `top_rated_movies`, функція `avg_review_rating`, pgvector `findSimilar`;
похідний `findByMovieId` з пагінацією; каскадне видалення рецензій у БД; **N+1** — див. нижче.

N+1 перевіряє не лог, а лічильник SQL-запитів Hibernate (`hibernate.generate_statistics=true`):
звичайний JPQL `SELECT r FROM Review r` + читання назви фільму → `1 + 5` запитів на 5 рецензій;
`findAll(Sort)` з `@EntityGraph` → рівно `1`; `findAll(Pageable)` → `2` (вибірка + `count`).
Якщо прибрати `@EntityGraph`, тест падає (перевірено).

## Ендпоінти

| Метод | Шлях | Відповідь |
|---|---|---|
| GET | `/api/movies` | перелік карток фільмів (`200`) |
| GET | `/api/movies?genre=Драма` | перелік, відфільтрований за жанром (`200`) |
| GET | `/api/movies?minRating=8` | фільми з рейтингом від 8 (`200`); поєднується з `genre` |
| GET | `/api/movies/page?page=0&size=5&sort=rating,desc` | сторінка `PageDto` (`200`); ті самі фільтри; невідоме поле `sort` → `400` |
| GET | `/api/movies/top?page=0&size=5` | сторінка з VIEW `top_rated_movies` (рейтинг ≥ 8), за замовчуванням рейтинг ↓ |
| GET | `/api/movies/search?q=нолан фантастика` | повнотекстовий пошук, найрелевантніші спершу (`200`); без `q` → `400` |
| GET | `/api/movies/{id}/similar?limit=5` | найсхожіші фільми за вектором (`200`); неіснуючий фільм → `404` |
| GET | `/api/movies/{id}/comments` | коментарі фільму з MongoDB, найновіші спершу (`200`); неіснуючий фільм → `404` |
| POST | `/api/movies/{id}/comments` | додати коментар з `CommentRequest` → `201`; неіснуючий фільм → `404` |
| PUT | `/api/movies/{id}/comments/{commentId}` | змінити коментар → `200`; немає (або чужий фільм) → `404`; невалідний → `400` |
| DELETE | `/api/movies/{id}/comments/{commentId}` | видалити коментар → `204`; немає (або чужий фільм) → `404` |
| GET | `/api/movies/{id}/average-review-rating` | середня оцінка рецензій зі збереженої функції (`200`); неіснуючий фільм → `404` |
| GET | `/api/movies/{id}` | один фільм з деталями (`200`); неіснуючий id → `404` |
| POST | `/api/movies` | створити фільм з тіла `MovieRequest` → `201 Created` |
| PUT | `/api/movies/{id}` | оновити фільм → `200`; неіснуючий id → `404` |
| DELETE | `/api/movies/{id}` | видалити фільм разом з його рецензіями (Postgres) і коментарями (Mongo) → `204`; неіснуючий id → `404` |
| GET | `/api/reviews` | перелік карток рецензій з назвою фільму (`movieTitle`) — один SQL-запит (`200`) |
| GET | `/api/reviews?movieId=1` | рецензії до одного фільму (`200`) |
| GET | `/api/reviews/page?movieId=1&page=0&size=5&sort=createdAt,desc` | сторінка рецензій (`200`); фільтр — похідний метод |
| GET | `/api/reviews/{id}` | одна рецензія з деталями (`200`); неіснуючий id → `404` |
| POST | `/api/reviews` | створити рецензію з `ReviewRequest` → `201`; неіснуючий фільм → `404` |
| PUT | `/api/reviews/{id}` | оновити рецензію → `200`; неіснуюча рецензія чи фільм → `404` |
| DELETE | `/api/reviews/{id}` | видалити рецензію → `204`; неіснуючий id → `404` |

Приклади `curl` — у [requests.md](requests.md).

## Помилки

Усі помилки повертаються в одному форматі `ErrorResponse`:

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Помилка валідації вхідних даних",
  "details": ["title: назва обов'язкова", "price: ціна має бути додатною"]
}
```

| Ситуація | Код |
|---|---|
| фільм / рецензія / коментар з таким id не існує (GET, PUT, DELETE) | `404` |
| коментар до неіснуючого фільму | `404` |
| рецензія посилається на неіснуючий фільм (POST, PUT) | `404` |
| тіло не пройшло валідацію `@Valid` — у `details` перелік полів | `400` |
| тіло не є коректним JSON | `400` |
| параметр не того типу (`/api/movies/abc`, `?minRating=abc`) | `400` |
| відсутній обов'язковий параметр (`/api/movies/search` без `q`) | `400` |
| сортування за полем, якого немає в білому списку (`?sort=foo,asc`; для `/top` — не колонка view) | `400` |

Правила валідації:
- `MovieRequest` — `title`, `director`, `genre` обов'язкові; `price` обов'язкова й додатна;
  `year`, `durationMinutes` додатні; `rating` від 0 до 10.
- `ReviewRequest` — `movieId`, `author`, `title`, `text` обов'язкові; `rating` обов'язкова, від 1 до 10.
- `CommentRequest` — `author`, `text` обов'язкові (текст до 1000 символів); `rating` обов'язкова, від 1 до 5.

## Тести

> Тести запускати під **Java 21** — Mockito не працює під новішими JDK (напр. 25).
> Потрібен запущений Docker — інтеграційні тести піднімають PostgreSQL (з pgvector) і MongoDB через Testcontainers.
>
> У `pom.xml` для тестів вимкнено Ryuk (`TESTCONTAINERS_RYUK_DISABLED=true`), як радить курс: на Rancher
> Desktop Ryuk не може змонтувати docker-сокет. Мінус: після аварійного завершення (`kill -9`) тестові
> контейнери треба прибрати вручну.
>
> Профіль Maven `colima` вмикається автоматично, якщо є `~/.colima/default/docker.sock` (на Docker Desktop
> він не активується). Colima не створює `/var/run/docker.sock`, тож профіль задає Testcontainers дві змінні:
> `DOCKER_HOST` — де шукати Docker, і `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock` — який шлях
> до сокета монтувати в службові контейнери (шлях усередині VM Colima). З нею Ryuk на Colima працює
> (перевірено), але вимкнений для сумісності з Rancher.

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw test
```

159 тестів трьох рівнів піраміди. Порядок класів і методів випадковий
(`src/test/resources/junit-platform.properties`) — тести не залежать один від одного.

**Модульні (Mockito, без Spring)** — репозиторії замокано, маппер справжній:
- `MovieServiceImplTest` — перелік без фільтрів, фільтр за жанром (через репозиторій),
  за мінімальним рейтингом (фільми без рейтингу відкидаються, межа включно), обидва фільтри разом;
  `findPage` мапить вміст і метадані сторінки, порожній жанр не передається як фільтр,
  до сортування додається `id` (без `?sort=` — сортування за `id`, явний `id` не дублюється),
  невідоме поле сортування → `InvalidSortException` без звернення до репозиторію;
  `findTopRated` мапить рядки view у картки, сортування за полем, що не є колонкою view → `InvalidSortException`;
  `averageReviewRating` повертає результат функції, для неіснуючого фільму — `404` без виклику функції;
  `search` — порожній запит не йде в БД, запит обрізається від пробілів, порядок релевантності зберігається;
  `findSimilar` — `404` для неіснуючого фільму, `limit` обмежується діапазоном 1–20;
  `delete` видаляє і коментарі фільму (а для неіснуючого — ні);
  `findById` / `update` / `delete` для неіснуючого id кидають `MovieNotFoundException`
  (і `update` нічого не зберігає); `create` повертає id від репозиторію; `update` бере id зі шляху.
- `ReviewServiceImplTest` — фільтр за фільмом; `findPage` передає `movieId` і мапить сторінку,
  невідоме поле сортування → `InvalidSortException`; `create` ставить `createdAt` з точністю до мікросекунд;
  `update` зберігає id і початковий `createdAt`; `create` / `update` до неіснуючого фільму →
  `MovieNotFoundException` без збереження; неіснуюча рецензія → `ReviewNotFoundException`.
- `CommentServiceImplTest` — коментарі до неіснуючого фільму (читання й додавання) → `404` без звернення
  до Mongo; `create` бере `movieId` зі шляху й ставить `createdAt` з точністю до мілісекунд;
  `update` змінює автора, оцінку й текст і зберігає `id`, `movieId`, `createdAt`; зміна й видалення
  лише через «свій» фільм, інакше `CommentNotFoundException` без збереження.
- `MapperTest` — `toDomain` не встановлює `id` (і `createdAt`), `toCard` містить лише поля картки;
  коментар бере `movieId` зі шляху.

**Зрізи веб-шару (`@WebMvcTest` + `MockMvc`, сервіс — `@MockitoBean`)**:
- `MovieControllerTest`, `ReviewControllerTest` — усі 5 ендпоінтів зі статусами `200/201/204`
  і полями через `jsonPath`; фільтри передаються в сервіс; `404` зі структурованим тілом;
  `400` для невалідного тіла (перелік у `details`, сервіс не викликається), некоректного JSON
  і параметра не того типу;
- `/page`: `?page=&size=&sort=` збираються в `Pageable` (перевірено через `ArgumentCaptor`),
  без параметрів — сторінка 0 розміром 20; `PageDto` з метаданими в JSON; невідоме поле сортування → `400`;
- `/top`: без `?sort=` — `rating,desc` (`@PageableDefault`), явний `?sort=` його перекриває;
  `/{id}/average-review-rating` — JSON результату і `404`; `/api/reviews/page` збирає `movieId` і `Pageable`;
- `/search` передає `q` у сервіс, без `q` → `400`; `/{id}/similar` — `limit` за замовчуванням 5;
- `CommentControllerTest` — список, `201`, `PUT` → `200`, `400` з `details` (оцінка поза 1–5, порожні поля),
  `404`, `204`.

**Тести репозиторію (`@DataJpaTest` + Testcontainers)** — див. розділ «Тести репозиторію: `@DataJpaTest`»:
- `MovieJpaRepositoryDataJpaTest` (12) — пагінація 25/10, сортування, фільтри (`@Query` і похідний метод),
  FTS за словом а не підрядком, кілька слів звужують, ранжування (назва > опис, частіше > рідше),
  тригер після оновлення, VIEW, функція, pgvector;
- `ReviewJpaRepositoryDataJpaTest` (5) — похідний `findByMovieId` з пагінацією, каскадне видалення
  в БД, N+1 (`1 + 5` запитів без графа, `1` з `@EntityGraph`, `2` для сторінки).
- Контейнер Postgres для них — `PostgresContainerConfiguration` (без Mongo: зрізу JPA він не потрібен);
  `TestcontainersConfiguration` для `@SpringBootTest` імпортує його й додає Mongo.

**Інтеграційні (`@SpringBootTest`, нічого не мокаємо) проти справжніх PostgreSQL і MongoDB**:
- БД — контейнери `pgvector/pgvector:pg16` і `mongo:7` з Testcontainers (`TestcontainersConfiguration`,
  `@ServiceConnection` сам прокидає параметри підключення в datasource і `spring.data.mongodb.uri`);
  підключаються через `@Import`. Контейнери статичні — по одному на весь прогін, хоча тестові класи
  піднімають різні контексти Spring. Схему й дані Postgres створюють ті самі міграції Liquibase.
- Чому `@ServiceConnection`, а не базовий клас `AbstractIntegrationTest` зі статичними контейнерами +
  `@DynamicPropertySource` (як у підказках 2.3 і 2.4): результат той самий — по одному спільному контейнеру,
  параметри підключення (і `spring.data.mongodb.uri`) прокидаються в Spring. `@ServiceConnection` (Spring Boot
  3.1+) робить це без ручного переліку властивостей, і саме його вимагав крок 8 заняття 2.1; тестові класи
  нічого не успадковують, лише `@Import(...)` потрібної конфігурації.
- `LiquibaseMigrationIntegrationTest` — усі дев'ять changeSet'ів у журналі `databasechangelog` у правильному
  порядку; зовнішній ключ `fk_reviews_movie` має `ON DELETE CASCADE`; view і функція існують у БД;
  `search_vector` має GIN-індекс, розширення `vector` встановлено; тригери заповнюють `search_vector`
  і `embedding` для вставленого напряму рядка; лічильник id зсунуто за seed-дані.
- `MovieStoreApiIntegrationTest` — автономний: `@BeforeEach` очищає обидві таблиці й колекцію коментарів,
  кожен тест сам створює свої дані через API:
  - повний цикл фільму створити → прочитати → оновити → видалити → `404`; створений фільм справді лежить у БД;
  - фільтри `genre` + `minRating`; рецензії за `movieId`;
  - пагінація: 25 фільмів і `size=10` → 10 у вмісті, `totalElements=25`, `totalPages=3`, на 3-й сторінці 5;
    потрібна сторінка в правильному порядку сортування; фільтри застосовуються до пагінації;
    невідоме поле сортування → `400`;
  - VIEW: `/top` віддає лише фільми з рейтингом ≥ 8 (межа включно), за рейтингом ↓; після `PUT`
    з вищим рейтингом фільм одразу з'являється у view;
  - FUNCTION: середнє з трьох рецензій (10, 7, 8) = `8.33`; без рецензій — `null`;
  - пагінація рецензій за `movieId` (похідний метод): сторінка, сортування, `totalElements` / `totalPages`;
  - FTS: знаходить за словом без урахування регістру й ставить збіг у назві вище за збіг в описі;
    кілька слів — через AND; після перейменування фільму пошук знаходить нову назву й не знаходить стару (тригер);
  - pgvector: найближчі — фільми того самого жанру з близьким рейтингом; неіснуючий фільм → `404`;
  - картки рецензій (перелік і сторінка) містять назву фільму;
  - видалення фільму видаляє і його рецензії (каскад у БД); видалення неіснуючого → `404`;
  - рецензія: `createdAt` однаковий у відповіді `POST` і в `GET`, не змінюється після `PUT`;
    до неіснуючого фільму → `404` і нічого не створено;
  - сторінки з однаковими значеннями сортування не перетинаються (6 фільмів з однаковою ціною, 3 сторінки по 2);
  - невалідні фільм / рецензія → `400` через реальну валідацію.
- `CommentApiIntegrationTest` — фільм у Postgres, коментарі в Mongo (обидва сховища чистяться перед кожним тестом):
  додавання й читання (найновіші спершу), коментар справді лежить у Mongo з `createdAt`; коментарі
  розділені за фільмами; до неіснуючого фільму → `404` і нічого не збережено; оцінка поза 1–5 → `400`;
  зміна коментаря (текст оновлено, `createdAt` той самий), зміна через чужий фільм → `404` і текст не
  змінено; видалення коментаря (повторне → `404`), через чужий фільм → `404`; видалення фільму прибирає
  його коментарі з Mongo.
