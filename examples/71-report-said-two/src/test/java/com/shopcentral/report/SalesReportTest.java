package com.shopcentral.report;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.Currency;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The report's fixtures from the course: five sold lines, four in INR and one in GBP. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SalesReportTest {

    private static final List<SaleLine> FIXTURES = List.of(
            new SaleLine("SC-000001", "shopcentral-in", "KURTA-COT-IND-M", "men", 1, Money.of("1499.00", "INR")),
            new SaleLine("SC-000001", "shopcentral-in", "TEA-ASM-250G", "tea", 2, Money.of("498.00", "INR")),
            new SaleLine("SC-000002", "shopcentral-in", "EARBUDS-BLK", "audio", 1, Money.of("2799.00", "INR")),
            new SaleLine("SC-000003", "shopcentral-in", "TEA-ASM-250G", "tea", 4, Money.of("996.00", "INR")),
            new SaleLine("SC-000004", "shopcentral-uk", "TEA-ASM-250G", "tea", 1, Money.of("4.99", "GBP")));

    private final SalesReport report = new SalesReport(Currency.getInstance("INR"), FIXTURES);

    @Test
    @Order(1)
    void countingCountsTheLinesNotTheUnits() {
        long lines = report.unitsBySkuCountingLines().get("TEA-ASM-250G");
        System.out.println("counting()            TEA-ASM-250G -> " + lines + "   (lines, not units)");

        assertThat(lines).isEqualTo(2);
    }

    @Test
    @Order(2)
    void summingIntAddsTheQuantities() {
        int units = report.unitsBySku().get("TEA-ASM-250G");
        System.out.println("summingInt(quantity)  TEA-ASM-250G -> " + units + "   (2 + 4 units, INR only)");

        assertThat(report.unitsBySku()).containsEntry("TEA-ASM-250G", 6);
    }

    @Test
    @Order(3)
    void theGbpLineIsLeftOutNotConverted() {
        // The UK order's tea line is in GBP: it belongs to the GBP report, not to the INR one.
        int gbpUnits = new SalesReport(Currency.getInstance("GBP"), FIXTURES).unitsBySku().get("TEA-ASM-250G");
        System.out.println("GBP report            TEA-ASM-250G -> " + gbpUnits + "   (the UK line, in its own report)");

        assertThat(report.unitsBySku().get("TEA-ASM-250G")).isEqualTo(6);
        assertThat(gbpUnits).isEqualTo(1);
    }
}
