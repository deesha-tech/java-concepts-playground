package com.shopcentral.report;

import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A sales report over sold lines in one currency. Lines in other currencies are left out, never converted.
 */
public final class SalesReport {

    private final List<SaleLine> lines;

    public SalesReport(Currency currency, List<SaleLine> lines) {
        this.lines = lines.stream().filter(line -> line.lineTotal().currency().equals(currency)).toList();
    }

    /**
     * The tempting version, and the bug from the reel: {@code counting()} counts the LINES in each group, not the
     * units on them. Two orders of Assam tea (2 units and 4 units) are two lines, so the report says 2.
     */
    public Map<String, Long> unitsBySkuCountingLines() {
        return lines.stream().collect(Collectors.groupingBy(SaleLine::sku, Collectors.counting()));
    }

    /** Units sold per SKU: {@code summingInt} adds each line's quantity. 2 + 4 = 6. */
    public Map<String, Integer> unitsBySku() {
        return lines.stream().collect(Collectors.groupingBy(SaleLine::sku, Collectors.summingInt(SaleLine::quantity)));
    }
}
