# Приклади запитів до MovieStore API (CRUD, пагінація, VIEW і функція, FTS, коментарі в MongoDB, помилки)

Запустіть застосунок разом із базами (`docker compose up -d --build`) або лише бази
(`docker compose up -d postgres mongo`) і застосунок локально (`./mvnw spring-boot:run`), потім виконайте запити.
Фільми й рецензії зберігаються в PostgreSQL, коментарі — у MongoDB; після перезапуску дані лишаються. Схему й стартові дані
(23 фільми, 7 рецензій) на чистій базі створюють міграції Liquibase.

## 1. Перелік фільмів (картки)

```bash
curl http://localhost:8080/api/movies
```

Очікувано: `200 OK`, масив карток `{ id, title, director, price, posterUrl, rating }`.

## 2. Перелік із фільтром за жанром

```bash
curl "http://localhost:8080/api/movies?genre=Драма"
```

Очікувано: `200 OK`, лише фільми цього жанру (без урахування регістру).
Невідомий жанр → порожній масив `[]`.

## 2a. Фільтр за мінімальним рейтингом

```bash
curl "http://localhost:8080/api/movies?minRating=8"

# фільтри можна поєднувати
curl "http://localhost:8080/api/movies?genre=Бойовик&minRating=8"
```

Очікувано: `200 OK`, лише фільми з `rating >= 8` (і заданого жанру, якщо він вказаний).

## 2b. Пагінація і сортування (`/api/movies/page`)

```bash
# перша сторінка по 5, найдорожчі спершу
curl "http://localhost:8080/api/movies/page?page=0&size=5&sort=price,desc"

# друга сторінка (page рахується з 0); сортування за кількома полями
curl "http://localhost:8080/api/movies/page?page=1&size=5&sort=rating,desc&sort=title,asc"

# фільтри + пагінація
curl "http://localhost:8080/api/movies/page?genre=Драма&minRating=8&sort=rating,desc"
```

Очікувано: `200 OK`, об'єкт `PageDto`:
`{ content: [картки], page, size, totalElements, totalPages }`.
Без параметрів — сторінка `0` розміром `20`; `size` більший за 100 обрізається до 100.

Дві різні сторінки на стартових даних (23 фільми, `size=5` → 5 сторінок):

```bash
curl "http://localhost:8080/api/movies/page?page=0&size=5&sort=price,desc"
# content: Дюна: Частина друга (229), Інтерстеллар (199), Володар перснів (199), Початок (189), Темний лицар (189)
# page: 0, size: 5, totalElements: 23, totalPages: 5

curl "http://localhost:8080/api/movies/page?page=1&size=5&sort=price,desc"
# content: Матриця (179), Паразити (179), Хрещений батько (169), Кримінальне чтиво (169), Будинок «Слово» (169)
# page: 1, totalElements і totalPages ті самі
```

Фільми з однаковою ціною йдуть за `id` — сервіс завжди додає `id` останнім полем сортування,
тож сторінки не перетинаються й нічого не пропускають.

## 2c. Сортування за невідомим полем → 400

```bash
curl -i "http://localhost:8080/api/movies/page?sort=foo,asc"
```

Очікувано: `HTTP/1.1 400`, `"message": "Неможливо сортувати за полем 'foo'"`.

## 3. Один фільм з деталями

```bash
curl http://localhost:8080/api/movies/1
```

Очікувано: `200 OK`, об'єкт
`{ id, title, director, price, year, durationMinutes, posterUrl, description, genre, rating }`.

## 4. Неіснуючий фільм → 404

```bash
curl -i http://localhost:8080/api/movies/999
```

Очікувано: статус `404 Not Found` з тілом

```json
{ "status": 404, "error": "Not Found", "message": "Фільм з id=999 не знайдено", "details": [] }
```

## 5. Створити фільм (POST → 201 Created)

```bash
curl -i -X POST http://localhost:8080/api/movies \
  -H "Content-Type: application/json" \
  -d '{"title":"Будинок «Слово»","director":"Тарас Томенко","price":169.00,"year":2021,"durationMinutes":125,"posterUrl":"/posters/budynok-slovo.jpg","description":"Історія письменників, яких заселили в харківський будинок «Слово».","genre":"Драма","rating":7.9}'
```

Очікувано: `HTTP/1.1 201` і JSON створеного фільму з призначеним сервером `id`.

## 6. Оновити фільм (PUT → 200 OK)

```bash
curl -i -X PUT http://localhost:8080/api/movies/1 \
  -H "Content-Type: application/json" \
  -d '{"title":"Тіні забутих предків (реставрація)","director":"Сергій Параджанов","price":189.00,"year":1965,"durationMinutes":97,"posterUrl":"/posters/tini-zabutykh-predkiv.jpg","description":"Відреставрована версія класики українського кіно.","genre":"Драма","rating":7.7}'
```

Очікувано: `HTTP/1.1 200` і JSON оновленого фільму.

## 7. Оновити неіснуючий фільм → 404

```bash
curl -i -X PUT http://localhost:8080/api/movies/999 \
  -H "Content-Type: application/json" \
  -d '{"title":"X","director":"Y","price":1,"genre":"Драма"}'
```

Очікувано: `HTTP/1.1 404`.

## 8. Видалити фільм (DELETE → 204 No Content)

```bash
curl -i -X DELETE http://localhost:8080/api/movies/2
```

Очікувано: `HTTP/1.1 204` (без тіла). Рецензії цього фільму видаляються разом із ним
(зовнішній ключ `ON DELETE CASCADE`):

```bash
curl "http://localhost:8080/api/reviews?movieId=2"   # []
```

## 9. Видалити неіснуючий фільм → 404

```bash
curl -i -X DELETE http://localhost:8080/api/movies/999
```

Очікувано: `HTTP/1.1 404`.

---

# Рецензії (`/api/reviews`)

Рецензія завжди прив'язана до фільму через `movieId`. Створити чи оновити рецензію
для неіснуючого фільму не можна — повертається `404`.

## 10. Перелік рецензій (картки)

```bash
curl http://localhost:8080/api/reviews
```

Очікувано: `200 OK`, масив карток `{ id, movieId, movieTitle, author, rating, title }`.
Назву фільму підвантажує `@EntityGraph` — на весь перелік іде один SQL-запит (див. «N+1» нижче).

## 11. Рецензії до конкретного фільму (фільтр)

```bash
curl "http://localhost:8080/api/reviews?movieId=1"
```

Очікувано: `200 OK`, лише рецензії до фільму з id=1.

## 12. Одна рецензія з деталями

```bash
curl http://localhost:8080/api/reviews/1
```

Очікувано: `200 OK`, об'єкт `{ id, movieId, author, rating, title, text, createdAt }`.

## 13. Неіснуюча рецензія → 404

```bash
curl -i http://localhost:8080/api/reviews/999
```

Очікувано: статус `404 Not Found`.

## 14. Створити рецензію (POST → 201 Created)

```bash
curl -i -X POST http://localhost:8080/api/reviews \
  -H "Content-Type: application/json" \
  -d '{"movieId":4,"author":"Богдан Р.","rating":9,"title":"Культова класика","text":"Ідея симуляції досі звучить свіжо, а екшн-сцени не застаріли."}'
```

Очікувано: `HTTP/1.1 201` і JSON рецензії з призначеними сервером `id` та `createdAt`.

## 15. Створити рецензію до неіснуючого фільму → 404

```bash
curl -i -X POST http://localhost:8080/api/reviews \
  -H "Content-Type: application/json" \
  -d '{"movieId":999,"author":"Богдан Р.","rating":9,"title":"X","text":"X"}'
```

Очікувано: `HTTP/1.1 404` (фільм з id=999 не знайдено).

## 16. Оновити рецензію (PUT → 200 OK)

```bash
curl -i -X PUT http://localhost:8080/api/reviews/1 \
  -H "Content-Type: application/json" \
  -d '{"movieId":1,"author":"Олена К.","rating":9,"title":"Поезія на екрані (переглянула вдруге)","text":"Вдруге помітила ще більше деталей у костюмах і обрядах."}'
```

Очікувано: `HTTP/1.1 200` і JSON оновленої рецензії; `createdAt` не змінюється.

## 17. Оновити неіснуючу рецензію → 404

```bash
curl -i -X PUT http://localhost:8080/api/reviews/999 \
  -H "Content-Type: application/json" \
  -d '{"movieId":1,"author":"X","rating":5,"title":"X","text":"X"}'
```

Очікувано: `HTTP/1.1 404`.

## 18. Видалити рецензію (DELETE → 204 No Content)

```bash
curl -i -X DELETE http://localhost:8080/api/reviews/2
```

Очікувано: `HTTP/1.1 204` (без тіла).

## 19. Видалити неіснуючу рецензію → 404

```bash
curl -i -X DELETE http://localhost:8080/api/reviews/999
```

Очікувано: `HTTP/1.1 404`.

---

# Помилки валідації та некоректні запити → 400

Усі помилки мають єдиний формат `{ status, error, message, details }`.

## 20. Невалідний фільм → 400 з переліком проблем

```bash
curl -i -X POST http://localhost:8080/api/movies \
  -H "Content-Type: application/json" \
  -d '{"title":"","price":-5,"rating":11}'
```

Очікувано: `HTTP/1.1 400`, порядок у `details` може відрізнятися:

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Помилка валідації вхідних даних",
  "details": [
    "title: назва обов'язкова",
    "director: режисер обов'язковий",
    "price: ціна має бути додатною",
    "genre: жанр обов'язковий",
    "rating: рейтинг не може бути більшим за 10"
  ]
}
```

## 21. Невалідна рецензія → 400

```bash
curl -i -X POST http://localhost:8080/api/reviews \
  -H "Content-Type: application/json" \
  -d '{"author":"Олена К.","rating":0}'
```

Очікувано: `HTTP/1.1 400`, у `details` — `movieId: фільм обов'язковий`,
`rating: оцінка має бути від 1 до 10`, `title: заголовок обов'язковий`, `text: текст обов'язковий`.

## 22. Некоректний JSON → 400

```bash
curl -i -X POST http://localhost:8080/api/movies \
  -H "Content-Type: application/json" \
  -d '{ bad json'
```

Очікувано: `HTTP/1.1 400`, `"message": "Некоректне тіло запиту"`.

## 23. Параметр не того типу → 400

```bash
curl -i http://localhost:8080/api/movies/abc
curl -i "http://localhost:8080/api/movies?minRating=abc"
```

Очікувано: `HTTP/1.1 400`, `"message": "Некоректне значення параметра 'id'"` (або `'minRating'`).

---

# Перевірка даних у PostgreSQL

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore \
  -c "SELECT id, title, release_year, genre, rating FROM movies ORDER BY id;"

docker exec moviestore-postgres psql -U moviestore -d moviestore \
  -c "SELECT id, movie_id, author, rating, title, created_at FROM reviews ORDER BY id;"
```

Створений через `POST` запис з'являється в таблиці й лишається після `docker compose down && docker compose up -d`.

## Журнал міграцій Liquibase

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore \
  -c "SELECT id, author, filename, orderexecuted, md5sum FROM databasechangelog ORDER BY orderexecuted;"
```

Очікувано: 7 рядків — `001-create-movies` … `005-seed-more-movies`, `006-create-top-rated-view`,
`006-create-avg-review-rating-function` з контрольними сумами.

---

# VIEW і збережена функція

## 24. Топ фільмів із VIEW `top_rated_movies` (пагінація поверх view)

```bash
curl "http://localhost:8080/api/movies/top?size=5"            # сторінка 0, рейтинг ↓ (за замовчуванням)
curl "http://localhost:8080/api/movies/top?page=1&size=5"     # наступна сторінка
curl "http://localhost:8080/api/movies/top?size=3&sort=price,asc"
```

Очікувано: `200 OK`, `PageDto` лише з фільмами з `rating >= 8` (на стартових даних — 16, тобто
4 сторінки по 5). Сторінка 0: Втеча з Шоушенка (9.3), Хрещений батько (9.2), Темний лицар (9.0),
Володар перснів (9.0), Кримінальне чтиво (8.9) — за рівного рейтингу порядок за `id`.

Сортування лише за `id, title, price, rating` (колонки view); інакше `400`:

```bash
curl -i "http://localhost:8080/api/movies/top?sort=year,asc"   # 400
```

Той самий view напряму в БД:

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore \
  -c "SELECT id, title, rating FROM top_rated_movies ORDER BY rating DESC LIMIT 5;"
```

## 25. Середня оцінка рецензій — збережена функція `avg_review_rating`

```bash
curl http://localhost:8080/api/movies/1/average-review-rating
# {"movieId":1,"averageReviewRating":9.0}     (рецензії з оцінками 10 і 8)

curl http://localhost:8080/api/movies/4/average-review-rating
# {"movieId":4,"averageReviewRating":null}    (рецензій немає)

curl -i http://localhost:8080/api/movies/999/average-review-rating
# 404 — фільм не знайдено
```

Та сама функція напряму в БД:

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore -c "SELECT avg_review_rating(1);"
```

# Пагінація рецензій

## 26. Сторінка рецензій (фільтр — похідний метод `findByMovieId`)

```bash
curl "http://localhost:8080/api/reviews/page?size=3&sort=createdAt,desc"
# 3 найновіші рецензії; totalElements: 7, totalPages: 3

curl "http://localhost:8080/api/reviews/page?movieId=1&sort=rating,desc"
# рецензії до фільму 1: Олена К. (10), Андрій М. (8); totalElements: 2
```

Поля сортування: `id, rating, createdAt, author, title`; інакше `400`.

---

# Повнотекстовий пошук (FTS)

## 27. Пошук за словом

```bash
curl -G "http://localhost:8080/api/movies/search" --data-urlencode "q=нолан"
# Інтерстеллар, Початок, Темний лицар — збіг у режисері

curl -G "http://localhost:8080/api/movies/search" --data-urlencode "q=драма"
# 8 фільмів жанру «Драма»
```

## 28. Кілька слів — усі мають бути в документі (AND)

```bash
curl -G "http://localhost:8080/api/movies/search" --data-urlencode "q=Нолан фантастика"
# Інтерстеллар, Початок (Темний лицар — бойовик, тож не підходить)
```

## 29. Пошук в описі і обмеження 'simple' (без стемінгу)

```bash
curl -G "http://localhost:8080/api/movies/search" --data-urlencode "q=карпатах"
# Тіні забутих предків — в описі саме ця словоформа

curl -G "http://localhost:8080/api/movies/search" --data-urlencode "q=Карпати"
# []  — інша словоформа, 'simple' її не зводить до спільної основи
```

## 30. Без параметра q → 400

```bash
curl -i "http://localhost:8080/api/movies/search"
```

Очікувано: `HTTP/1.1 400`, `"message": "Відсутній обов'язковий параметр 'q'"`.

Те саме напряму в БД (з рангом):

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore -c \
  "SELECT title, ts_rank(search_vector, plainto_tsquery('simple','нолан')) AS rank
   FROM movies WHERE search_vector @@ plainto_tsquery('simple','нолан') ORDER BY rank DESC;"
```

# «Схожі фільми» (pgvector)

## 31. Найсхожіші фільми

```bash
curl "http://localhost:8080/api/movies/2/similar"
# до «Інтерстеллара»: Дюна: Частина друга, Початок, Темний лицар, Паразити, Володар перснів

curl "http://localhost:8080/api/movies/9/similar?limit=3"
# до «Втечі з Шоушенка»: Форрест Ґамп, Одержимість, Будинок «Слово»

curl -i "http://localhost:8080/api/movies/999/similar"   # 404
```

Відстані напряму в БД:

```bash
docker exec moviestore-postgres psql -U moviestore -d moviestore -c \
  "SELECT title, round((embedding <-> (SELECT embedding FROM movies WHERE id = 2))::numeric, 3) AS distance
   FROM movies WHERE id <> 2 ORDER BY distance LIMIT 4;"
```

# Коментарі (MongoDB)

## 32. Додати коментар (POST → 201)

```bash
curl -i -X POST http://localhost:8080/api/movies/1/comments \
  -H "Content-Type: application/json" \
  -d '{"author":"Олена К.","rating":5,"text":"Карпати як живі!"}'
```

Очікувано: `HTTP/1.1 201`,
`{"id":"6b11a6d9…","movieId":1,"author":"Олена К.","rating":5,"text":"Карпати як живі!","createdAt":"2026-12-03T17:28:57.036Z"}`
(`id` — `ObjectId` з MongoDB).

## 33. Коментарі фільму (найновіші спершу)

```bash
curl http://localhost:8080/api/movies/1/comments
```

## 34. Коментар до неіснуючого фільму → 404

```bash
curl -i -X POST http://localhost:8080/api/movies/999/comments \
  -H "Content-Type: application/json" \
  -d '{"author":"Олена К.","rating":5,"text":"Текст"}'
```

Очікувано: `HTTP/1.1 404`, `"message": "Фільм з id=999 не знайдено"` — у Mongo нічого не записано.

## 35. Невалідний коментар → 400

```bash
curl -i -X POST http://localhost:8080/api/movies/1/comments \
  -H "Content-Type: application/json" \
  -d '{"author":"","rating":6}'
```

Очікувано: `HTTP/1.1 400`, у `details` — `rating: оцінка має бути від 1 до 5`,
`author: автор обов'язковий`, `text: текст обов'язковий`.

## 36. Змінити коментар (PUT → 200 / 404)

```bash
curl -i -X PUT http://localhost:8080/api/movies/1/comments/<id-коментаря> \
  -H "Content-Type: application/json" \
  -d '{"author":"Олена К.","rating":4,"text":"Переглянула ще раз — уже не так вразило"}'
# 200 — змінено автора/оцінку/текст; id, movieId і createdAt ті самі

curl -i -X PUT http://localhost:8080/api/movies/2/comments/<id-коментаря> \
  -H "Content-Type: application/json" \
  -d '{"author":"Чужий","rating":1,"text":"Т"}'
# 404 — коментар належить фільму 1, а не 2; нічого не змінено
```

## 36a. Видалити коментар (DELETE → 404 / 204)

```bash
curl -i -X DELETE http://localhost:8080/api/movies/2/comments/<id-коментаря>   # 404 — коментар не цього фільму, він лишається
curl -i -X DELETE http://localhost:8080/api/movies/1/comments/<id-коментаря>   # 204 — видалено через «свій» фільм
curl -i -X DELETE http://localhost:8080/api/movies/1/comments/<id-коментаря>   # 404 — уже видалено
```

## 37. Видалення фільму прибирає його коментарі з Mongo

```bash
curl -i -X DELETE http://localhost:8080/api/movies/1
docker exec moviestore-mongo mongosh --quiet moviestore --eval 'db.comments.countDocuments({movieId: 1})'
# 0
```

Колекція напряму в MongoDB:

```bash
docker exec moviestore-mongo mongosh --quiet moviestore --eval 'printjson(db.comments.find().toArray())'
docker exec moviestore-mongo mongosh --quiet moviestore --eval 'printjson(db.comments.getIndexes())'
```

---

# Проблема N+1 у логах SQL

Запустіть застосунок із профілем `sql-log` і подивіться, скільки запитів іде на перелік рецензій:

```bash
MOVIESTORE_PROFILES=sql-log docker compose up -d --build
curl -s http://localhost:8080/api/reviews > /dev/null
docker logs moviestore 2>&1 | grep org.hibernate.SQL | tail -3
```

Очікувано: **один** `select ... from reviews r1_0 left join movies m1_0 on m1_0.id=r1_0.movie_id ...`
(без `@EntityGraph` тут було б 1 + 6 запитів: окремий `select ... from movies where id=?` на кожен фільм).

```bash
curl -s "http://localhost:8080/api/reviews/page?size=3" > /dev/null
docker logs moviestore 2>&1 | grep org.hibernate.SQL | tail -2
```

Очікувано: 2 запити — вибірка сторінки з `LEFT JOIN movies` і `select count(...)` для метаданих `Page`.

Повернутися до звичайного запуску: `docker compose up -d` (без змінної).
