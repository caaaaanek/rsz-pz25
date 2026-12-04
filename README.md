# rsz-pz23 — MovieStore

Навчальний інтернет-магазин фільмів (практичне заняття 2.3 — CRUD власної сутності в PostgreSQL,
пагінація й сортування, VIEW і збережена функція; лише backend). Продовження проєкту з Модуля 1 і
занять 2.1–2.2: фільми (`Movie`) і рецензії (`Review`) з повним CRUD у **PostgreSQL**, схема й стартові
дані — **міграції Liquibase** (`ddl-auto: validate`). На цьому занятті додано пагінацію рецензій
через похідний метод, SQL-view `top_rated_movies` і збережену функцію `avg_review_rating`.

**Стек:** Spring Boot 3.4.13, Java 21, Maven, Spring Data JPA (Hibernate), PostgreSQL 16, Liquibase, Testcontainers.

## Структура

Пакет `com.ua.moviestore`, багатошарова архітектура з інтерфейсами на межах шарів:

- `domain` — JPA-сутності `Movie`, `Review` (таблиці `movies`, `reviews`)
- `repository` — доменні інтерфейси `MovieRepository` / `ReviewRepository`;
  in-memory реалізації лишились у коді як ілюстрація DIP (див. примітку нижче)
- `repository/jpa` — Spring Data репозиторії `MovieJpaRepository` / `ReviewJpaRepository`
  і адаптери `JpaMovieRepositoryAdapter` / `JpaReviewRepositoryAdapter` (`@Primary`),
  що реалізують доменні інтерфейси
- `service` — `MovieService` / `ReviewService` + реалізації, маппери `MovieMapper` / `ReviewMapper`
- `service/Pages` — спільне для пагінованих методів: перевірка `?sort=` і мапінг `Page<T>` → `PageDto`
- `web` — `MovieController`, `ReviewController`; DTO `...CardDto` / `...DetailDto` (вихідні),
  `...Request` (вхідні, без `id`, з правилами валідації), `PageDto` (сторінка переліку),
  `MovieReviewRatingDto` (результат збереженої функції)
- `web` — `GlobalExceptionHandler` (`@RestControllerAdvice`) і `ErrorResponse` — єдиний формат помилок
- `exception` — `MovieNotFoundException`, `ReviewNotFoundException` (`404`), `InvalidSortException` (`400`)
- `resources/db/changelog` — міграції Liquibase (див. нижче)

Java-сидери (`MovieSeeder`, `ReviewSeeder`) прибрано: стартові дані тепер створює міграція,
тож у них єдине джерело.

**Про in-memory реалізації.** `InMemoryMovieRepository` / `InMemoryReviewRepository` з Модуля 1 позначено
`@Profile("inmemory")`, щоб вони не конфліктували з JPA-адаптерами (як радить заняття 2.1). Але JPA-адаптери
мають `@Primary` без профілю, тож навіть із `--spring.profiles.active=inmemory` Spring інжектить JPA-реалізацію
(так само в еталоні курсу) — профіль лише створює додаткові біни. Тобто in-memory код лишився ілюстрацією
того, що сервіс залежить від інтерфейсу, а не робочим режимом. Крім того, він спрощений: сортування сторінок
лише за `id`, а VIEW і збережена функція є тільки в PostgreSQL (`UnsupportedOperationException`).
Щоб профіль справді перемикав сховище, JPA-адаптерам потрібен `@Profile("!inmemory")`.

## Запуск

### Усе через Docker Compose

```bash
docker compose up -d --build   # PostgreSQL + застосунок на http://localhost:8080
docker compose logs -f moviestore
docker compose down            # зупинити (том із даними лишається)
docker compose down -v         # зупинити й видалити дані
```

`docker-compose.yml` піднімає два сервіси:
- `postgres` — `postgres:16-alpine`, БД/користувач/пароль `moviestore`, том `moviestore-pgdata`
  (дані зберігаються між перезапусками), healthcheck `pg_isready`;
- `moviestore` — застосунок; стартує лише коли БД `healthy`, підключення через
  `SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/moviestore`.

Під час старту застосунку Liquibase сам застосовує нові міграції — окремих команд не потрібно.

### Локально (для розробки)

```bash
docker compose up -d postgres                                  # лише БД на localhost:5432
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
    └── 006-top-rated-view-and-avg-function.yaml   VIEW top_rated_movies + FUNCTION avg_review_rating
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

## Ендпоінти

| Метод | Шлях | Відповідь |
|---|---|---|
| GET | `/api/movies` | перелік карток фільмів (`200`) |
| GET | `/api/movies?genre=Драма` | перелік, відфільтрований за жанром (`200`) |
| GET | `/api/movies?minRating=8` | фільми з рейтингом від 8 (`200`); поєднується з `genre` |
| GET | `/api/movies/page?page=0&size=5&sort=rating,desc` | сторінка `PageDto` (`200`); ті самі фільтри; невідоме поле `sort` → `400` |
| GET | `/api/movies/top?page=0&size=5` | сторінка з VIEW `top_rated_movies` (рейтинг ≥ 8), за замовчуванням рейтинг ↓ |
| GET | `/api/movies/{id}/average-review-rating` | середня оцінка рецензій зі збереженої функції (`200`); неіснуючий фільм → `404` |
| GET | `/api/movies/{id}` | один фільм з деталями (`200`); неіснуючий id → `404` |
| POST | `/api/movies` | створити фільм з тіла `MovieRequest` → `201 Created` |
| PUT | `/api/movies/{id}` | оновити фільм → `200`; неіснуючий id → `404` |
| DELETE | `/api/movies/{id}` | видалити фільм разом з його рецензіями → `204 No Content`; неіснуючий id → `404` |
| GET | `/api/reviews` | перелік карток рецензій (`200`) |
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
| фільм / рецензія з таким id не існує (GET, PUT, DELETE) | `404` |
| рецензія посилається на неіснуючий фільм (POST, PUT) | `404` |
| тіло не пройшло валідацію `@Valid` — у `details` перелік полів | `400` |
| тіло не є коректним JSON | `400` |
| параметр не того типу (`/api/movies/abc`, `?minRating=abc`) | `400` |
| сортування за полем, якого немає в білому списку (`?sort=foo,asc`; для `/top` — не колонка view) | `400` |

Правила валідації:
- `MovieRequest` — `title`, `director`, `genre` обов'язкові; `price` обов'язкова й додатна;
  `year`, `durationMinutes` додатні; `rating` від 0 до 10.
- `ReviewRequest` — `movieId`, `author`, `title`, `text` обов'язкові; `rating` обов'язкова, від 1 до 10.

## Тести

> Тести запускати під **Java 21** — Mockito не працює під новішими JDK (напр. 25).
> Потрібен запущений Docker — інтеграційні тести піднімають PostgreSQL через Testcontainers.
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

97 тестів трьох рівнів піраміди. Порядок класів і методів випадковий
(`src/test/resources/junit-platform.properties`) — тести не залежать один від одного.

**Модульні (Mockito, без Spring)** — репозиторії замокано, маппер справжній:
- `MovieServiceImplTest` — перелік без фільтрів, фільтр за жанром (через репозиторій),
  за мінімальним рейтингом (фільми без рейтингу відкидаються, межа включно), обидва фільтри разом;
  `findPage` мапить вміст і метадані сторінки, порожній жанр не передається як фільтр,
  до сортування додається `id` (без `?sort=` — сортування за `id`, явний `id` не дублюється),
  невідоме поле сортування → `InvalidSortException` без звернення до репозиторію;
  `findTopRated` мапить рядки view у картки, сортування за полем, що не є колонкою view → `InvalidSortException`;
  `averageReviewRating` повертає результат функції, для неіснуючого фільму — `404` без виклику функції;
  `findById` / `update` / `delete` для неіснуючого id кидають `MovieNotFoundException`
  (і `update` нічого не зберігає); `create` повертає id від репозиторію; `update` бере id зі шляху.
- `ReviewServiceImplTest` — фільтр за фільмом; `findPage` передає `movieId` і мапить сторінку,
  невідоме поле сортування → `InvalidSortException`; `create` ставить `createdAt` з точністю до мікросекунд;
  `update` зберігає id і початковий `createdAt`; `create` / `update` до неіснуючого фільму →
  `MovieNotFoundException` без збереження; неіснуюча рецензія → `ReviewNotFoundException`.
- `MapperTest` — `toDomain` не встановлює `id` (і `createdAt`), `toCard` містить лише поля картки.

**Зрізи веб-шару (`@WebMvcTest` + `MockMvc`, сервіс — `@MockitoBean`)**:
- `MovieControllerTest`, `ReviewControllerTest` — усі 5 ендпоінтів зі статусами `200/201/204`
  і полями через `jsonPath`; фільтри передаються в сервіс; `404` зі структурованим тілом;
  `400` для невалідного тіла (перелік у `details`, сервіс не викликається), некоректного JSON
  і параметра не того типу;
- `/page`: `?page=&size=&sort=` збираються в `Pageable` (перевірено через `ArgumentCaptor`),
  без параметрів — сторінка 0 розміром 20; `PageDto` з метаданими в JSON; невідоме поле сортування → `400`;
- `/top`: без `?sort=` — `rating,desc` (`@PageableDefault`), явний `?sort=` його перекриває;
  `/{id}/average-review-rating` — JSON результату і `404`; `/api/reviews/page` збирає `movieId` і `Pageable`.

**Інтеграційні (`@SpringBootTest`, нічого не мокаємо) проти справжнього PostgreSQL**:
- БД — контейнер `postgres:16-alpine` з Testcontainers (`TestcontainersConfiguration`, `@ServiceConnection`
  сам прокидає url/user/password у datasource); підключається через `@Import`. Контейнер статичний —
  один на весь прогін, хоча тестові класи піднімають різні контексти Spring. Схему й дані в ньому
  створюють ті самі міграції Liquibase, що й у застосунку.
- Чому `@ServiceConnection`, а не базовий клас `AbstractIntegrationTest` зі `static PostgreSQLContainer` +
  `@DynamicPropertySource` (як у підказці): результат той самий — один спільний контейнер, параметри
  підключення прокидаються в datasource. `@ServiceConnection` (Spring Boot 3.1+) робить це без ручного
  переліку властивостей, і саме його вимагав крок 8 заняття 2.1; тестові класи нічого не успадковують,
  лише `@Import(TestcontainersConfiguration.class)`.
- `LiquibaseMigrationIntegrationTest` — усі сім changeSet'ів у журналі `databasechangelog` у правильному
  порядку; зовнішній ключ `fk_reviews_movie` має `ON DELETE CASCADE`; view і функція існують у БД;
  лічильник id зсунуто за seed-дані.
- `MovieStoreApiIntegrationTest` — автономний: `@BeforeEach` очищає обидві таблиці (`deleteAll()`),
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
  - видалення фільму видаляє і його рецензії (каскад у БД); видалення неіснуючого → `404`;
  - рецензія: `createdAt` не змінюється після `PUT`; до неіснуючого фільму → `404` і нічого не створено;
  - невалідні фільм / рецензія → `400` через реальну валідацію.
