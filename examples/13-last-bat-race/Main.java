import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Java Concepts Playground · Ep 13 · Your database has transactions. It still sold the last bat twice
 *
 * One left-handed cricket bat is left in the Mumbai warehouse. Shoppers click Buy at the same moment.
 * This file races them against three versions of checkout and checks the result of each:
 *
 *   1. read, check, write        what READ COMMITTED allows: both read 1, both write, stock -1   ✗
 *   2. SELECT ... FOR UPDATE      the row lock: the second shopper waits, then sees 0                ✓
 *   3. a version column           no lock: the late UPDATE ... WHERE version = ? changes 0 rows      ✓
 *   + a rollback gives the bat back, because the lock and the change live inside one transaction
 *
 * The stock row is simulated in plain Java so the file runs anywhere, with no database. Each method says which SQL it
 * stands for. In the course you build the real thing on PostgreSQL with JDBC (JdbcStockLevelRepository) and prove it
 * with a concurrent test (OversellingRaceTest).
 *
 * Run it:
 *   - in GitHub Codespaces: it runs once when the codespace opens; run it again with "Run" above main(),
 *     or type  java Main.java  in the terminal
 *   - on your machine (Java 17 or later):  java Main.java
 *
 * Concepts: transactions are not locks; READ COMMITTED; SELECT ... FOR UPDATE (pessimistic locking);
 * a version column (optimistic locking); rollback; testing a race with a CountDownLatch.
 */
public class Main {

    /** One row of inventory.stock_level: the quantity, its version, and the database's row lock. */
    static final class StockRow {
        int quantity;
        long version;
        final ReentrantLock rowLock = new ReentrantLock(true);

        StockRow(int quantity) { this.quantity = quantity; }

        synchronized int read() { return quantity; }                         // a plain SELECT: no lock, sees committed data
        synchronized long readVersion() { return version; }
        synchronized void decrement() { quantity--; version++; }             // UPDATE ... SET quantity = quantity - 1
        synchronized void increment() { quantity++; version++; }
        /** UPDATE ... SET quantity = quantity - 1, version = version + 1 WHERE version = ?  →  rows changed (0 or 1) */
        synchronized int decrementIfVersion(long seen) {
            if (version != seen) return 0;
            quantity--; version++;
            return 1;
        }
    }

    /** The time between reading and writing: a network round trip, a price check, a payment call. */
    static void somethingTakesAMoment() {
        try { Thread.sleep(40); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ✗ 1. Read, check, write. Inside a transaction, but READ COMMITTED lets both shoppers read 1 before either writes.
    static boolean buyReadCheckWrite(StockRow row) {
        int onStock = row.read();                 // SELECT quantity_on_stock ...           → 1, for both shoppers
        somethingTakesAMoment();
        if (onStock <= 0) return false;           // if (1 > 0) ✓                           → true, for both
        row.decrement();                          // UPDATE ... quantity = quantity - 1     → 0, then -1
        return true;                              // order placed, twice
    }

    // ✓ 2. SELECT ... FOR UPDATE. The lock lives as long as the transaction: a second shopper waits at the SELECT.
    static boolean buyForUpdate(StockRow row) {
        row.rowLock.lock();                       // SELECT quantity_on_stock ... FOR UPDATE  (BEGIN ... the row is ours)
        try {
            int onStock = row.read();
            somethingTakesAMoment();
            if (onStock <= 0) return false;       // the second shopper gets here after the commit, and reads 0
            row.decrement();
            return true;
        } finally {
            row.rowLock.unlock();                 // COMMIT releases the lock
        }
    }

    // ✓ 3. A version column. No lock while deciding; the UPDATE only succeeds if nobody changed the row since the read.
    static boolean buyWithVersion(StockRow row) {
        int onStock = row.read();                 // SELECT quantity_on_stock, version ...
        long seen = row.readVersion();
        somethingTakesAMoment();
        if (onStock <= 0) return false;
        return row.decrementIfVersion(seen) == 1; // UPDATE ... WHERE version = ?   →  0 rows: someone was first, "sold out"
    }

    // + The lock and the change are one unit of work: if the payment fails, ROLLBACK puts the bat back.
    static boolean buyButPaymentFails(StockRow row) {
        row.rowLock.lock();                       // BEGIN; SELECT ... FOR UPDATE
        try {
            if (row.read() <= 0) return false;
            row.decrement();                      // UPDATE → 0
            throw new IllegalStateException("payment declined");
        } catch (IllegalStateException paymentFailed) {
            row.increment();                      // ROLLBACK: the database undoes the UPDATE
            return false;
        } finally {
            row.rowLock.unlock();
        }
    }

    interface Checkout { boolean buy(StockRow row); }

    /** Starts every shopper at the same instant (a CountDownLatch) and counts the orders placed. */
    static int race(int shoppers, StockRow row, Checkout checkout) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(shoppers);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < shoppers; i++) results.add(pool.submit(() -> { go.await(); return checkout.buy(row); }));
        go.countDown();
        int orders = 0;
        for (Future<Boolean> r : results) if (r.get()) orders++;
        pool.shutdown();
        return orders;
    }

    public static void main(String[] args) throws Exception {
        System.out.println("One left-handed bat (BAT-EW-LH) in the Mumbai warehouse. Shoppers click Buy together.\n");

        StockRow a = new StockRow(1);
        int ordersA = race(2, a, Main::buyReadCheckWrite);
        System.out.printf("1. read, check, write      2 shoppers → %d orders, stock %d%n", ordersA, a.quantity);
        check("read-check-write sells the last bat twice (READ COMMITTED)", ordersA == 2 && a.quantity == -1);

        StockRow b = new StockRow(1);
        int ordersB = race(8, b, Main::buyForUpdate);
        System.out.printf("%n2. SELECT ... FOR UPDATE    8 shoppers → %d order,  stock %d%n", ordersB, b.quantity);
        check("with the row lock exactly one shopper gets the bat", ordersB == 1 && b.quantity == 0);

        StockRow c = new StockRow(1);
        int ordersC = race(8, c, Main::buyWithVersion);
        System.out.printf("%n3. version column          8 shoppers → %d order,  stock %d%n", ordersC, c.quantity);
        check("with the version column exactly one shopper gets the bat", ordersC == 1 && c.quantity == 0);

        StockRow d = new StockRow(1);
        boolean placed = buyButPaymentFails(d);
        System.out.printf("%n+  payment fails            order placed: %s, stock %d%n", placed, d.quantity);
        check("a rollback gives the bat back", !placed && d.quantity == 1);

        System.out.println("\nRemember: a transaction alone doesn't stop a race. A lock or a version does.");
        System.out.println("Try it: change the shoppers in race(...) to 50, or remove somethingTakesAMoment() and run a few times.");
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "   ✓ " : "   ✗ ") + what);
        if (!ok) System.exit(1);
    }
}
