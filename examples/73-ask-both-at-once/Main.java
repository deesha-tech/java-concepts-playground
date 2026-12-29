import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Ep 73 · The product page asks pricing and inventory one after the other. Ask both at once.
 *
 * The cotton kurta has five variants. For each one the page needs a PRICE (pricing) and an "in stock" badge
 * (inventory). Here each lookup takes 300 ms, like a call to another service.
 *
 *   One after the other: 5 variants x (price + stock) = 10 x 300 ms, about 3 seconds.
 *   All at once:         every lookup starts now, so about 300 ms.
 *
 * The two parts are not equally important, and the code says so:
 *   - no price  -> no page: a late price fails the request (ProviderUnavailableException, a 502)
 *   - no badge  -> still a page: a late or failing stock answer becomes null ("unknown") and the page is served
 *
 * Concepts: CompletableFuture.supplyAsync on a pool of its own, thenCombine, allOf, orTimeout,
 * completeOnTimeout(null), exceptionally(null).
 *
 * Run it: java Main.java
 */
public class Main {

    // ---------- the slice of ShopCentral this needs ----------

    record Variant(String sku) {
    }

    record Product(String key, List<Variant> variants) {
    }

    /** The price the page shows; the course's ProductPrice carries far more (discounts, the price it was). */
    record ProductPrice(String sku, String amount) {
    }

    interface ProductPriceService {
        ProductPrice priceOf(Product product, String sku);
    }

    interface AvailabilityService {
        boolean isAvailable(String sku, String store);
    }

    /** 502 provider-unavailable: a system ShopCentral depends on did not answer in time. */
    static class ProviderUnavailableException extends RuntimeException {
        ProviderUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    // ---------- the fan-out, as in the course (CJ-19 Lab 3) ----------

    static final class VariantOffers {

        private final ProductPriceService prices;
        private final AvailabilityService availability;
        private final Executor executor;
        private final Duration deadline;

        VariantOffers(ProductPriceService prices, AvailabilityService availability, Executor executor,
                      Duration deadline) {
            this.prices = prices;
            this.availability = availability;
            this.executor = executor;
            this.deadline = deadline;
        }

        /** One variant as the page offers it. {@code available} is null when it is not known. */
        record Offer(Variant variant, ProductPrice price, Boolean available) {
        }

        List<Offer> of(Product product, List<Variant> variants, String store) {
            List<CompletableFuture<Offer>> offers = new ArrayList<>();
            for (Variant variant : variants) {
                // supplyAsync: start now, on our executor, and hand back a future at once.
                CompletableFuture<ProductPrice> price = CompletableFuture.supplyAsync(
                        () -> prices.priceOf(product, variant.sku()), executor);
                CompletableFuture<Boolean> available = availabilityOf(variant, store);
                // thenCombine: when both are in, make one value of the two.
                offers.add(price.thenCombine(available, (thePrice, isAvailable) ->
                        new Offer(variant, thePrice, isAvailable)));
            }
            // allOf completes when every future has; its own value is nothing, the offers are read from the list.
            CompletableFuture<List<Offer>> all = CompletableFuture.allOf(offers.toArray(new CompletableFuture<?>[0]))
                    .thenApply(done -> offers.stream().map(CompletableFuture::join).toList());
            try {
                return all.orTimeout(deadline.toMillis(), TimeUnit.MILLISECONDS).join();
            } catch (CompletionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof TimeoutException) {
                    throw new ProviderUnavailableException("The prices of " + product.key()
                            + " did not arrive within " + deadline.toMillis() + " ms.", cause);
                }
                if (cause instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw e;
            }
        }

        /** The optional part: on time it is the answer; late or failing it is "unknown", never an error. */
        private CompletableFuture<Boolean> availabilityOf(Variant variant, String store) {
            return CompletableFuture.supplyAsync(() -> availability.isAvailable(variant.sku(), store), executor)
                    .completeOnTimeout(null, deadline.toMillis(), TimeUnit.MILLISECONDS)
                    .exceptionally(failure -> null);
        }
    }

    // ---------- the demo ----------

    static final long LOOKUP_MS = 300;
    static final long SLOW_MS = 5_000;
    static final Duration DEADLINE = Duration.ofMillis(1_000);

    static final Product KURTA = new Product("cotton-kurta", List.of(
            new Variant("KURTA-COT-IND-S"), new Variant("KURTA-COT-IND-M"), new Variant("KURTA-COT-IND-L"),
            new Variant("KURTA-COT-WHT-M"), new Variant("KURTA-COT-WHT-L")));

    public static void main(String[] args) {
        ExecutorService pool = Executors.newFixedThreadPool(20);   // a pool of its own for the lookups
        try {
            System.out.println("cotton-kurta: 5 variants, each needs a price and a stock answer (300 ms per lookup)");
            System.out.println();

            // 1. One after the other.
            ProductPriceService prices = pricing(LOOKUP_MS);
            AvailabilityService stock = inventory(LOOKUP_MS);
            long start = System.nanoTime();
            for (Variant variant : KURTA.variants()) {
                prices.priceOf(KURTA, variant.sku());
                stock.isAvailable(variant.sku(), "in-mumbai-dc");
            }
            System.out.printf("1. One after the other : %,5d ms%n", millisSince(start));

            // 2. All at once.
            VariantOffers offers = new VariantOffers(prices, stock, pool, DEADLINE);
            start = System.nanoTime();
            List<VariantOffers.Offer> page = offers.of(KURTA, KURTA.variants(), "in-mumbai-dc");
            System.out.printf("2. All at once         : %,5d ms%n", millisSince(start));
            print(page);

            // 3. Pricing is slow: no prices, no page.
            VariantOffers slowPrices = new VariantOffers(pricing(SLOW_MS), inventory(LOOKUP_MS), pool, DEADLINE);
            start = System.nanoTime();
            try {
                slowPrices.of(KURTA, KURTA.variants(), "in-mumbai-dc");
                System.out.println("3. Slow pricing        : served (this should not happen)");
            } catch (ProviderUnavailableException e) {
                System.out.printf("3. Slow pricing        : %,5d ms  502 provider-unavailable: %s%n",
                        millisSince(start), e.getMessage());
            }

            // 4. Inventory is slow: the badge says "unknown", the page is still served.
            VariantOffers slowStock = new VariantOffers(pricing(LOOKUP_MS), inventory(SLOW_MS), pool, DEADLINE);
            start = System.nanoTime();
            page = slowStock.of(KURTA, KURTA.variants(), "in-mumbai-dc");
            System.out.printf("4. Slow inventory      : %,5d ms  page served, stock unknown%n", millisSince(start));
            print(page);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Every variant of the kurta is ₹1,499.00 in the course's seed. */
    static ProductPriceService pricing(long delayMs) {
        return (product, sku) -> {
            sleep(delayMs);
            return new ProductPrice(sku, "₹1,499.00");
        };
    }

    /** Units at the Mumbai warehouse in the course's seed: S 40, M 47, L 54, white M 61, white L 68. */
    static AvailabilityService inventory(long delayMs) {
        return (sku, store) -> {
            sleep(delayMs);
            return switch (sku) {
                case "KURTA-COT-IND-S" -> 40;
                case "KURTA-COT-IND-M" -> 47;
                case "KURTA-COT-IND-L" -> 54;
                case "KURTA-COT-WHT-M" -> 61;
                case "KURTA-COT-WHT-L" -> 68;
                default -> 0;
            } > 0;
        };
    }

    static void print(List<VariantOffers.Offer> page) {
        for (VariantOffers.Offer offer : page) {
            String badge = offer.available() == null ? "stock unknown"
                    : offer.available() ? "in stock" : "out of stock";
            System.out.printf("     %-16s %s  %s%n", offer.variant().sku(), offer.price().amount(), badge);
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted");
        }
    }

    static long millisSince(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
