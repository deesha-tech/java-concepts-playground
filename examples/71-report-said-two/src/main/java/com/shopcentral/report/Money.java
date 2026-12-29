package com.shopcentral.report;

import java.math.BigDecimal;
import java.util.Currency;

/** An amount in one currency. ShopCentral's Money does far more; the report only needs the currency. */
public record Money(BigDecimal amount, Currency currency) {

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }
}
