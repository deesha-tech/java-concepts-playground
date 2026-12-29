import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Java Concepts Playground · Ep 15 · The @Transactional is there. The rollback isn't
 *
 * A price import updates prices, then saves a report of what it imported, and the report fails. The method is
 * marked @Transactional, so both should roll back together. This file shows why that only happens when the call goes
 * through a proxy, the way Spring does it, and the two calls that skip the proxy:
 *
 *   1. through the proxy             BEGIN → your code → exception → ROLLBACK: prices unchanged      ✓
 *   2. created with new              no proxy in front: no transaction, the prices stay changed        ✗
 *   3. this.write(...) inside        self-invocation: the call never leaves the object, no transaction ✗
 *
 * Spring builds this proxy for you (TransactionInterceptor inside an AOP proxy). Here it is written by hand with
 * java.lang.reflect.Proxy, about twenty lines, so you can see exactly what @Transactional relies on. In the course the
 * real version is PriceBatchWriter, its own Spring bean, proved by DeclarativeTransactionTest.
 *
 * Run it:
 *   - in GitHub Codespaces: it runs once when the codespace opens; run it again with "Run" above main(),
 *     or type  java Main.java  in the terminal
 *   - on your machine (Java 17 or later):  java Main.java
 *
 * Concepts: @Transactional; proxies (JDK dynamic proxies; Spring AOP); the TransactionInterceptor's
 * begin / commit / rollback; self-invocation; one unit of work.
 */
public class Main {

    /** Our own @Transactional: a marker the proxy looks for, like Spring's. */
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
    @interface Transactional {}

    record Price(String sku, long paise) {}

    /** A tiny database with transactions: changes inside a transaction can be rolled back. */
    static final class Database {
        final Map<String, Long> prices = new HashMap<>();
        final List<String> reports = new java.util.ArrayList<>();
        private Map<String, Long> snapshot;          // the state at BEGIN, for ROLLBACK
        private List<String> reportsSnapshot;

        boolean inTransaction() { return snapshot != null; }
        void begin() { snapshot = new HashMap<>(prices); reportsSnapshot = new java.util.ArrayList<>(reports); }
        void commit() { snapshot = null; }
        void rollback() { prices.clear(); prices.putAll(snapshot); reports.clear(); reports.addAll(reportsSnapshot); snapshot = null; }
    }

    interface PriceImport {
        void write(List<Price> batch, String report);
        void importAll(List<Price> batch, String report);
    }

    /** The class with the annotation. Its own code knows nothing about transactions. */
    static class PriceBatchWriter implements PriceImport {
        final Database db; final boolean reportFails;
        PriceBatchWriter(Database db, boolean reportFails) { this.db = db; this.reportFails = reportFails; }

        @Transactional
        public void write(List<Price> batch, String report) {
            batch.forEach(p -> db.prices.put(p.sku(), p.paise()));            // prices.saveAll(batch)
            if (reportFails) throw new IllegalStateException("The report could not be saved");
            db.reports.add(report);                                           // reports.save(progress)
        }

        // Not @Transactional: it calls write() on "this", the object itself, not on the proxy.
        public void importAll(List<Price> batch, String report) {
            this.write(batch, report);
        }
    }

    /** What Spring's proxy does for a @Transactional method: begin, call, commit, or roll back on an exception. */
    @SuppressWarnings("unchecked")
    static <T> T transactional(T target, Database db, Class<T> type) {
        InvocationHandler interceptor = (proxy, method, args) -> {
            Method onTarget = target.getClass().getMethod(method.getName(), method.getParameterTypes());
            if (!onTarget.isAnnotationPresent(Transactional.class)) return call(target, method, args);
            db.begin();                                                       // BEGIN
            try {
                Object result = call(target, method, args);
                db.commit();                                                  // COMMIT
                return result;
            } catch (RuntimeException e) {
                db.rollback();                                                // ROLLBACK
                throw e;
            }
        };
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, interceptor);
    }

    static Object call(Object target, Method method, Object[] args) {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException e) { throw (RuntimeException) e.getCause(); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    static Database seeded() { Database db = new Database(); db.prices.put("TAWA-CI-28", 123_400L); return db; }
    static final List<Price> BATCH = List.of(new Price("TAWA-CI-28", 99_900L));

    public static void main(String[] args) {
        System.out.println("A price import changes TAWA-CI-28 from ₹1,234.00 to ₹999.00, then saving its report fails.\n");

        Database db1 = seeded();
        PriceImport viaProxy = transactional(new PriceBatchWriter(db1, true), db1, PriceImport.class);
        run(() -> viaProxy.write(BATCH, "import-0002"));
        System.out.printf("1. through the proxy        price now %s%n", rupees(db1.prices.get("TAWA-CI-28")));
        check("the exception rolled the price back", db1.prices.get("TAWA-CI-28") == 123_400L);

        Database db2 = seeded();
        PriceImport plain = new PriceBatchWriter(db2, true);
        run(() -> plain.write(BATCH, "import-0003"));
        System.out.printf("%n2. created with new         price now %s, reports %s%n", rupees(db2.prices.get("TAWA-CI-28")), db2.reports);
        check("without the proxy the annotation does nothing: half a unit of work", db2.prices.get("TAWA-CI-28") == 99_900L && db2.reports.isEmpty());

        Database db3 = seeded();
        PriceImport proxied = transactional(new PriceBatchWriter(db3, true), db3, PriceImport.class);
        run(() -> proxied.importAll(BATCH, "import-0004"));
        System.out.printf("%n3. this.write(...) inside   price now %s, reports %s%n", rupees(db3.prices.get("TAWA-CI-28")), db3.reports);
        check("self-invocation skips the proxy: no transaction, the price stays changed", db3.prices.get("TAWA-CI-28") == 99_900L);

        System.out.println("\nRemember: @Transactional works on the proxy, not on your object.");
        System.out.println("Try it: mark importAll() @Transactional too and run case 3 again. What changes, and why?");
    }

    static void run(Runnable r) { try { r.run(); } catch (IllegalStateException expected) { System.out.println("   (" + expected.getMessage() + ")"); } }
    static String rupees(long paise) { return String.format("₹%,d.%02d", paise / 100, paise % 100); }
    static void check(String what, boolean ok) {
        System.out.println((ok ? "   ✓ " : "   ✗ ") + what);
        if (!ok) System.exit(1);
    }
}
