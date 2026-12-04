package com.ozerler.marble.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Turkish number notation from TDK yazım kuralları (23 Ocak 2019).
 * Grouping is a dot, the fraction mark is a comma, and the percent sign
 * sits immediately before the number. Commercial money words are written
 * without spaces.
 */
public final class TurkishNumbers {

    private static final int MONEY_SCALE = 2;
    private static final int MAX_QUANTITY_SCALE = 4;
    private static final String[] ONES = {
            "", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz"
    };
    private static final String[] TENS = {
            "", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan"
    };
    private static final String[] SCALES = {"", "bin", "milyon", "milyar", "trilyon"};

    private TurkishNumbers() {
    }

    public static String money(BigDecimal value) {
        if (value == null) {
            return "";
        }
        return format(value, MONEY_SCALE, MONEY_SCALE);
    }

    public static String quantity(BigDecimal value) {
        if (value == null) {
            return "";
        }
        BigDecimal normalized = value.stripTrailingZeros();
        if (normalized.scale() < 0) {
            normalized = normalized.setScale(0);
        }
        int scale = Math.min(normalized.scale(), MAX_QUANTITY_SCALE);
        return format(normalized, 0, scale);
    }

    public static String fixed(BigDecimal value, int fractionDigits) {
        if (value == null) {
            return "";
        }
        int digits = Math.max(0, fractionDigits);
        return format(value, digits, digits);
    }

    public static String integer(long value) {
        return format(BigDecimal.valueOf(value), 0, 0);
    }

    public static String percent(BigDecimal value) {
        if (value == null) {
            return "";
        }
        String body = quantity(value);
        if (body.startsWith("-")) {
            return "%-" + body.substring(1);
        }
        return "%" + body;
    }

    /**
     * Digit form plus the bitişik commercial reading used on invoices,
     * checks and promissory notes: {@code 650,35 (altıyüzelliTL,otuzbeşkr.)}.
     */
    public static String commercial(BigDecimal value) {
        if (value == null) {
            return "";
        }
        return money(value) + " (" + moneyWords(value) + ")";
    }

    public static String moneyWords(BigDecimal value) {
        if (value == null) {
            return "";
        }
        BigDecimal scaled = value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        boolean negative = scaled.signum() < 0;
        BigDecimal absolute = scaled.abs();
        long lira = absolute.longValue();
        int kurus = absolute.remainder(BigDecimal.ONE).movePointRight(MONEY_SCALE).intValue();
        StringBuilder words = new StringBuilder();
        if (negative) {
            words.append("eksi");
        }
        words.append(integerWords(lira)).append("TL");
        if (kurus > 0) {
            words.append(',').append(integerWords(kurus)).append("kr.");
        }
        return words.toString();
    }

    private static String integerWords(long value) {
        if (value == 0) {
            return "sıfır";
        }
        if (value < 0) {
            return "eksi" + integerWords(-value);
        }
        StringBuilder words = new StringBuilder();
        int scale = 0;
        long remaining = value;
        while (remaining > 0 && scale < SCALES.length) {
            int group = (int) (remaining % 1000);
            if (group != 0) {
                String part = underThousand(group);
                if (scale == 1 && group == 1) {
                    part = "";
                }
                words.insert(0, part + SCALES[scale]);
            }
            remaining /= 1000;
            scale++;
        }
        return words.toString();
    }

    private static String underThousand(int value) {
        int hundreds = value / 100;
        int tens = (value % 100) / 10;
        int ones = value % 10;
        StringBuilder words = new StringBuilder();
        if (hundreds > 1) {
            words.append(ONES[hundreds]);
        }
        if (hundreds > 0) {
            words.append("yüz");
        }
        words.append(TENS[tens]);
        words.append(ONES[ones]);
        return words.toString();
    }

    private static String format(BigDecimal value, int minFraction, int maxFraction) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.forLanguageTag("tr-TR"));
        symbols.setDecimalSeparator(',');
        symbols.setGroupingSeparator('.');
        DecimalFormat format = new DecimalFormat();
        format.setDecimalFormatSymbols(symbols);
        format.setGroupingUsed(true);
        format.setGroupingSize(3);
        format.setMinimumFractionDigits(minFraction);
        format.setMaximumFractionDigits(maxFraction);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }
}
