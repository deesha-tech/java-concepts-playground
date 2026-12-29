# Ep 71 · The report said 2. The warehouse shipped 6

## What the reel showed

The sales report says Assam tea (`TEA-ASM-250G`) sold 2. The warehouse packed 6. Both orders are in the data:
one shopper bought 2 packs, another bought 4. `groupingBy(SaleLine::sku, counting())` counts the **lines** in
each group, so two order lines become "2". `summingInt(SaleLine::quantity)` adds the **units** on those lines:
2 + 4 = 6. The report also works in one currency: the UK order's tea line is in GBP, so the INR report leaves it
out instead of adding it.

## Run it

```bash
./mvnw -q test
```

In Codespaces this runs once when the terminal opens. The code is in
`src/main/java/com/shopcentral/report/SalesReport.java` and the fixtures are in
`src/test/java/com/shopcentral/report/SalesReportTest.java`.

## What you'll see

```
counting()            TEA-ASM-250G -> 2   (lines, not units)
summingInt(quantity)  TEA-ASM-250G -> 6   (2 + 4 units, INR only)
GBP report            TEA-ASM-250G -> 1   (the UK line, in its own report)
```

All three tests pass: they pin the wrong answer (2), the right one (6) and the currency filter.

## Where it comes from

ShopCentral, Core Java Programming (DTA-06), session **CJ-10 · Java 8: collectors**, Lab 6 (the sales report).
The fixtures and the `summingInt` collector are the course's. The `counting()` method is the tempting first
version, added here to show the difference. ShopCentral's `Money` is cut down to an amount and a currency.
