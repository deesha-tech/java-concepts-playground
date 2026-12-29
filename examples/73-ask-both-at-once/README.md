# Ep 73 · Price, then stock, five times over. Ask both at once

## What the reel showed

The product page for the cotton kurta needs a price and an "in stock" badge for each of its five variants. Asked
one after the other, that is ten waits in a row. Neither answer depends on the other, so `supplyAsync` starts
every lookup at once, `thenCombine` pairs each price with its stock answer, and `allOf` waits for all of them
within one deadline (`orTimeout`).

The two answers are not equally important, and the code says so:

- **No price, no page.** A price that misses the deadline fails the request with `ProviderUnavailableException`
  (a `502 provider-unavailable`).
- **No badge, still a page.** A stock answer that is late (`completeOnTimeout(null, ...)`) or fails
  (`exceptionally(failure -> null)`) becomes "unknown", and the page is served.

## Run it

```bash
java Main.java
```

In Codespaces this runs once when the terminal opens. Each lookup is simulated with a 300 ms sleep; a slow one
sleeps 5 seconds; the deadline is 1 second.

## What you'll see

Timings vary by a few milliseconds.

```
1. One after the other : 3,030 ms
2. All at once         :   310 ms
     KURTA-COT-IND-S  ₹1,499.00  in stock
     ...
3. Slow pricing        : 1,012 ms  502 provider-unavailable: The prices of cotton-kurta did not arrive within 1000 ms.
4. Slow inventory      : 1,005 ms  page served, stock unknown
     KURTA-COT-IND-S  ₹1,499.00  stock unknown
     ...
```

## Where it comes from

ShopCentral, Core Java Programming (DTA-06), session **CJ-19 · CompletableFuture and HttpClient**, Lab 3
(`VariantOffers`, the product page's fan-out). The `of` and `availabilityOf` methods follow the course code line
for line. Simplified here: pricing and inventory are two lambdas that sleep instead of the real services, the
price is a plain string, and bundles and "no store" are left out. The prices and Mumbai stock levels are the
course's seed values.
