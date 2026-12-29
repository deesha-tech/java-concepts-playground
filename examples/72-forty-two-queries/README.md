# Ep 72 · One product list, 42 queries

## What the reel showed

The catalogue page lists 41 products with their variants. The code looks innocent: load the products, then read
each product's variants. But `variants` is a lazy `@OneToMany`, so Hibernate sends one `SELECT` for the products
and then one more for each product's variants the first time the list is touched: **1 + 41 = 42 statements**.
That is the N+1. The fix is to say what you need up front: a `JOIN FETCH` query brings the products and all 90
variants back in **one** statement, and an `@EntityGraph` does the same for one product without writing JPQL.

The numbers are not guessed: Hibernate's statistics count every prepared statement and every collection fetch,
and the test asserts them.

## Run it

```bash
./mvnw -q test
```

In Codespaces this runs once when the terminal opens. It starts Spring Boot with an in-memory H2 database seeded
with ShopCentral's 41 products and 90 variants (`src/main/resources/data.sql`). The queries are in
`src/main/java/com/shopcentral/catalog/ProductEntityRepository.java`; the test is
`src/test/java/com/shopcentral/catalog/QueryDesignTest.java`.

To see every SQL statement as well:

```bash
./mvnw -q test -Dlogging.level.org.hibernate.SQL=DEBUG
```

## What you'll see

```
N+1 (findAllByOrderByPosition, then variants().size())   42 statements, 41 collection fetches, 90 variants
JOIN FETCH (findAllWithVariants)                          1 statements,  0 collection fetches, 90 variants
@EntityGraph (findWithVariantsByKey "cotton-kurta")       1 statements,  0 collection fetches,  5 variants
```

## Where it comes from

ShopCentral, Spring Data JPA (DTA-24), session **JPA-02 · Repositories and query design**, Lab 4 (the N+1,
reproduced and fixed). The repository methods and the assertions (1 + 41 statements, 41 collection fetches,
90 variants; one statement with `JOIN FETCH`) are the course's. Simplified here: the course runs on PostgreSQL
with Flyway and a much richer product entity (names, slugs, categories, bundles, `@BatchSize`); this example uses
H2 and keeps only the key, position, status and variants.
