package com.stardust.fieldsales.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Currency formatting helpers for Bangladeshi Taka (BDT, ৳) stored in minor units (paisa).
 */
public class MoneyUtil {
    private static final DecimalFormat AMOUNT_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        AMOUNT_FORMAT = new DecimalFormat("#,##0.00", symbols);
    }

    /**
     * Formats an integer paisa amount (100 paisa = ৳1.00) into a display string such as {@code ৳1,250.00}.
     */
    public static String formatBdt(long minorUnits) {
        boolean negative = minorUnits < 0;
        double major = Math.abs(minorUnits) / 100.0;
        String formatted = AMOUNT_FORMAT.format(major);
        return negative ? "-৳" + formatted : "৳" + formatted;
    }
}
