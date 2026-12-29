import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Java Concepts Playground · Ep 61 · Tomorrow we sell in the UK and Germany. Who touches the checkout?
 *
 * ShopCentral's prices include tax. India, the UK and Germany each tax a product category at their own rate. Put
 * that in one if/else on the country, and every new country edits the same method that every checkout runs.
 * The strategy pattern gives each country its own class behind one interface, chosen at run time:
 *
 *   1. one interface      TaxStrategy: country(), ratePermyriad(category), taxIncludedIn(gross, category)
 *   2. one class each     IndianGst, UkVat, GermanMwSt
 *   3. chosen at run time TaxStrategies.forCountry("GB"): the caller never knows which class answered
 *   4. no rules, no sale  forCountry("US") is refused, instead of charging a guessed rate
 *
 * The rates below are the course's seed data for the exercise, not tax advice. In the course the real version is
 * pricing/domain/TaxStrategy.java with TaxStrategies, proved by TaxStrategyTest (Stage 1, CJ-04).
 *
 * Run it:
 *   - in GitHub Codespaces: it runs once when the codespace opens; run it again with "Run" above main(),
 *     or type  java Main.java  in the terminal
 *   - on your machine (Java 17 or later):  java Main.java
 *
 * Concepts: strategy pattern; interfaces with default methods; polymorphism; open for extension;
 * a registry chosen at run time; BigDecimal tax maths.
 */
public class Main {

    enum TaxCategory { STANDARD, APPAREL, FOOD, BOOKS }

    /** One interface. Callers ask "how much tax is in this price?" and never see which country answered. */
    interface TaxStrategy {
        String country();

        int ratePermyriad(TaxCategory category);         // 1800 is 18 %

        default BigDecimal taxIncludedIn(BigDecimal gross, TaxCategory category) {
            BigDecimal net = gross.multiply(BigDecimal.valueOf(10_000))
                    .divide(BigDecimal.valueOf(10_000L + ratePermyriad(category)), gross.scale(), RoundingMode.HALF_EVEN);
            return gross.subtract(net);
        }
    }

    static final class IndianGst implements TaxStrategy {
        public String country() { return "IN"; }
        public int ratePermyriad(TaxCategory c) {
            return switch (c) { case APPAREL -> 1200; case FOOD -> 500; case BOOKS -> 0; default -> 1800; };
        }
    }

    static final class UkVat implements TaxStrategy {
        public String country() { return "GB"; }
        public int ratePermyriad(TaxCategory c) {
            return c == TaxCategory.FOOD || c == TaxCategory.BOOKS ? 0 : 2000;
        }
    }

    static final class GermanMwSt implements TaxStrategy {
        public String country() { return "DE"; }
        public int ratePermyriad(TaxCategory c) {
            return c == TaxCategory.FOOD || c == TaxCategory.BOOKS ? 700 : 1900;
        }
    }

    /** One class per country, registered by country code. A new country is a new class and one entry in the list. */
    static final class TaxStrategies {
        private final Map<String, TaxStrategy> byCountry = new LinkedHashMap<>();

        TaxStrategies(List<TaxStrategy> strategies) {
            for (TaxStrategy s : strategies) {
                if (byCountry.put(s.country(), s) != null) throw new IllegalArgumentException("Two tax strategies for " + s.country());
            }
        }

        TaxStrategy forCountry(String country) {
            TaxStrategy s = byCountry.get(country);
            if (s == null) throw new IllegalArgumentException("No tax rules for country '" + country + "'");
            return s;
        }
    }

    public static void main(String[] args) {
        TaxStrategies taxes = new TaxStrategies(List.of(new IndianGst(), new UkVat(), new GermanMwSt()));

        System.out.println("The same checkout code, three countries:");
        record Sale(String country, String price, TaxCategory category, String symbol) {}
        for (Sale sale : List.of(
                new Sale("IN", "2519.10", TaxCategory.STANDARD, "₹"),
                new Sale("GB", "120.00", TaxCategory.STANDARD, "£"),
                new Sale("DE", "119.00", TaxCategory.STANDARD, "€"))) {
            BigDecimal tax = taxes.forCountry(sale.country()).taxIncludedIn(new BigDecimal(sale.price()), sale.category());
            System.out.println("  " + sale.country() + "  " + sale.symbol() + sale.price() + " includes " + sale.symbol() + tax + " tax");
        }

        System.out.println("A country with no rules:");
        try {
            taxes.forCountry("US");
        } catch (IllegalArgumentException e) {
            System.out.println("  ✓ " + e.getMessage());
        }

        check(taxes.forCountry("GB").taxIncludedIn(new BigDecimal("120.00"), TaxCategory.STANDARD).compareTo(new BigDecimal("20.00")) == 0,
                "£120.00 at 20 % includes £20.00");
        check(taxes.forCountry("IN").taxIncludedIn(new BigDecimal("2519.10"), TaxCategory.STANDARD).compareTo(new BigDecimal("384.27")) == 0,
                "₹2519.10 at 18 % includes ₹384.27");
        System.out.println("All checks passed ✓");
    }

    static void check(boolean ok, String rule) {
        if (!ok) throw new AssertionError(rule);
    }
}
