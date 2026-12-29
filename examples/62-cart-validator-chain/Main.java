import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Java Concepts Playground · Ep 62 · A new cart rule by tonight. How many classes change?
 *
 * Every cart write in ShopCentral passes through the cart rules: a quantity limit, a known SKU, and white-glove
 * delivery for expensive items. In the course they are Spring beans: each rule is a CartValidator @Bean with an
 * @Order, Spring injects them as a List<CartValidator> in that order, and CartValidatorChain (@Primary) runs every
 * rule on the same result. A new rule is one more @Bean: nobody who uses the chain changes.
 *
 * This file does the same without Spring, so you can see the shape:
 *
 *   1. one interface        CartValidator.validate(cart, result)
 *   2. the rules, in order  quantity limit → known SKU → white glove   (Spring: @Order(1), (2), (3))
 *   3. the chain            runs every rule and collects every violation, so the shopper sees all the problems at once
 *   4. a new rule           added to the list; the code that calls the chain does not change
 *
 * In the course the real version is order/application/CartValidatorChain.java and the rule beans in
 * OrderConfiguration.java, proved by InjectionChoicesTest (Stage 2, Spring Boot).
 *
 * Run it:
 *   - in GitHub Codespaces: it runs once when the codespace opens; run it again with "Run" above main(),
 *     or type  java Main.java  in the terminal
 *   - on your machine (Java 17 or later):  java Main.java
 *
 * Concepts: chain of rules; functional interfaces and lambdas; open for extension; List injection and @Order;
 * @Primary; collecting every violation.
 */
public class Main {

    record Line(String sku, int quantity, long unitPricePaise) {}

    record Cart(List<Line> lines) {}

    /** What the rules found: violations (with a code) and actions. */
    static final class Result {
        final List<String> violations = new ArrayList<>();
        final List<String> actions = new ArrayList<>();
    }

    @FunctionalInterface
    interface CartValidator {
        void validate(Cart cart, Result result);
    }

    static CartValidator quantityLimit(int max) {
        return (cart, result) -> cart.lines().forEach(l -> {
            if (l.quantity() > max) result.violations.add("quantity-limit: max " + max + " per line, " + l.sku() + " has " + l.quantity());
        });
    }

    static CartValidator knownSku(Set<String> catalog) {
        return (cart, result) -> cart.lines().forEach(l -> {
            if (!catalog.contains(l.sku())) result.violations.add("unknown-sku: " + l.sku());
        });
    }

    static CartValidator whiteGlove(long thresholdPaise) {
        return (cart, result) -> {
            boolean required = cart.lines().stream().anyMatch(l -> l.unitPricePaise() >= thresholdPaise);
            result.actions.add("setRequiresWhiteGlove=" + required);
        };
    }

    /** The chain is itself a CartValidator. It runs every rule, in order, on the same result. */
    static final class CartValidatorChain implements CartValidator {
        private final List<CartValidator> rules;

        CartValidatorChain(List<CartValidator> rules) {   // Spring passes every other CartValidator bean, sorted by @Order
            this.rules = List.copyOf(rules);
        }

        @Override
        public void validate(Cart cart, Result result) {
            for (CartValidator rule : rules) rule.validate(cart, result);
        }
    }

    /** The checkout use case only knows "the cart validator". It never changes when a rule is added. */
    static Result check(CartValidator validator, Cart cart) {
        Result result = new Result();
        validator.validate(cart, result);
        return result;
    }

    public static void main(String[] args) {
        Set<String> catalog = Set.of("TSHIRT-BLK-M", "SOFA-3-SEATER");
        Cart cart = new Cart(List.of(new Line("NO-SUCH-SKU", 99, 1_000)));

        List<CartValidator> rules = new ArrayList<>(List.of(quantityLimit(10), knownSku(catalog), whiteGlove(5_000_000)));
        Result first = check(new CartValidatorChain(rules), cart);
        System.out.println("Three rules, one cart: 99 × NO-SUCH-SKU");
        first.violations.forEach(v -> System.out.println("  ✗ " + v));
        first.actions.forEach(a -> System.out.println("  → " + a));

        System.out.println("Tonight's new rule: no more than 3 lines in a sale cart. One more entry in the list:");
        rules.add((c, r) -> { if (c.lines().size() > 3) r.violations.add("sale-line-limit: max 3 lines"); });
        Cart big = new Cart(List.of(new Line("TSHIRT-BLK-M", 1, 49_900), new Line("TSHIRT-BLK-M", 1, 49_900),
                new Line("TSHIRT-BLK-M", 1, 49_900), new Line("SOFA-3-SEATER", 1, 7_499_900)));
        Result second = check(new CartValidatorChain(rules), big);
        second.violations.forEach(v -> System.out.println("  ✗ " + v));
        second.actions.forEach(a -> System.out.println("  → " + a));

        check(first.violations.size() == 2 && first.violations.get(0).startsWith("quantity-limit")
                && first.violations.get(1).startsWith("unknown-sku"), "every rule runs, in order");
        check(second.violations.size() == 1 && second.actions.contains("setRequiresWhiteGlove=true"), "the new rule joined the chain");
        System.out.println("All checks passed ✓");
    }

    static void check(boolean ok, String rule) {
        if (!ok) throw new AssertionError(rule);
    }
}
