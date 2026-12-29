import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Java Concepts Playground · Ep 60 · 40 bags in the warehouse. "Out of stock" on the site
 *
 * The warehouse sends a stock file. One row says " rice-basmati-5kg " (lower case, a stray space) and the catalog
 * knows the product as "RICE-BASMATI-5KG". While a SKU is a plain String those are two different keys: the stock
 * lands under a key the site never asks for, and the product shows "out of stock".
 *
 *   1. SKU as a String          Map<String, Integer>: the lookup misses, the site shows 0           ✗
 *   2. SKU as a value object    Sku.of(...) trims and upper-cases, so both rows are the same key      ✓
 *   3. bad input                "TSHIRT BLK", "AB" and "   " are refused when the Sku is made         ✓
 *
 * A Sku that exists is valid: a private constructor, one static factory that normalises then validates, and
 * equals/hashCode on the value. No other class ever checks a SKU again. In the course the real version is
 * catalog/domain/Sku.java, proved by SkuTest (Stage 1, CJ-02).
 *
 * Run it:
 *   - in GitHub Codespaces: it runs once when the codespace opens; run it again with "Run" above main(),
 *     or type  java Main.java  in the terminal
 *   - on your machine (Java 17 or later):  java Main.java
 *
 * Concepts: value object; static factory; private constructor; invariants checked once; primitive obsession;
 * equals and hashCode; immutability.
 */
public class Main {

    /** The value object: if you hold a Sku, it is valid. */
    static final class Sku {
        static final int MIN_LENGTH = 3;
        static final int MAX_LENGTH = 40;
        private static final Pattern FORMAT = Pattern.compile("[A-Z0-9]+(-[A-Z0-9]+)*");

        private final String value;

        private Sku(String value) {                     // nobody outside can skip the checks
            this.value = value;
        }

        static Sku of(String raw) {                     // normalise, then validate
            Objects.requireNonNull(raw, "sku");
            String normalised = raw.strip().toUpperCase(Locale.ROOT);
            if (normalised.isEmpty()) {
                throw new IllegalArgumentException("A SKU cannot be blank");
            }
            if (normalised.length() < MIN_LENGTH || normalised.length() > MAX_LENGTH) {
                throw new IllegalArgumentException("A SKU has " + MIN_LENGTH + " to " + MAX_LENGTH
                        + " characters, but '" + normalised + "' has " + normalised.length());
            }
            if (!FORMAT.matcher(normalised).matches()) {
                throw new IllegalArgumentException("A SKU is letters and digits in groups joined by single hyphens, "
                        + "but was '" + normalised + "'");
            }
            return new Sku(normalised);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Sku that && value.equals(that.value);
        }

        @Override
        public int hashCode() {
            return value.hashCode();
        }

        @Override
        public String toString() {
            return value;
        }
    }

    public static void main(String[] args) {
        String fromWarehouse = " rice-basmati-5kg ";   // the stock file
        String fromCatalog = "RICE-BASMATI-5KG";       // the product page asks with this

        System.out.println("1. SKU as a String");
        Map<String, Integer> stockByString = new HashMap<>();
        stockByString.put(fromWarehouse, 40);
        int shown = stockByString.getOrDefault(fromCatalog, 0);
        System.out.println("  warehouse has 40, the site shows: " + shown + "   ✗ out of stock");

        System.out.println("2. SKU as a value object");
        Map<Sku, Integer> stock = new HashMap<>();
        stock.put(Sku.of(fromWarehouse), 40);
        int shownNow = stock.getOrDefault(Sku.of(fromCatalog), 0);
        System.out.println("  warehouse has 40, the site shows: " + shownNow + "   ✓ same key: " + Sku.of(fromWarehouse));

        System.out.println("3. Bad input is refused at the door");
        for (String bad : List.of("TSHIRT BLK", "AB", "   ", "TSHIRT--BLK")) {
            try {
                Sku.of(bad);
                System.out.println("  ✗ accepted '" + bad + "'");
            } catch (IllegalArgumentException e) {
                System.out.println("  ✓ " + e.getMessage());
            }
        }

        check(shown == 0, "plain Strings really miss the stock");
        check(shownNow == 40, "the value object finds it");
        check(Sku.of("  rice-basmati-5kg ").equals(Sku.of("RICE-BASMATI-5KG")), "two spellings, one SKU");
        System.out.println("All checks passed ✓");
    }

    static void check(boolean ok, String rule) {
        if (!ok) throw new AssertionError(rule);
    }
}
