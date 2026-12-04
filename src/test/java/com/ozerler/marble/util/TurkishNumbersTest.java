package com.ozerler.marble.util;

import java.math.BigDecimal;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import com.ozerler.marble.web.GridTexts;

class TurkishNumbersTest {

    @Test
    void groupsFourOrMoreDigitsWithDotsAndKeepsShorterNumbersPlain() {
        Assertions.assertThat(TurkishNumbers.integer(999)).isEqualTo("999");
        Assertions.assertThat(TurkishNumbers.integer(4_567)).isEqualTo("4.567");
        Assertions.assertThat(TurkishNumbers.integer(326_197)).isEqualTo("326.197");
        Assertions.assertThat(TurkishNumbers.integer(49_750_812L)).isEqualTo("49.750.812");
        Assertions.assertThat(TurkishNumbers.quantity(new BigDecimal("1250000")))
                .isEqualTo("1.250.000");
    }

    @Test
    void separatesFractionsWithAComma() {
        Assertions.assertThat(TurkishNumbers.quantity(new BigDecimal("15.2"))).isEqualTo("15,2");
        Assertions.assertThat(TurkishNumbers.quantity(new BigDecimal("5.26"))).isEqualTo("5,26");
        Assertions.assertThat(TurkishNumbers.money(new BigDecimal("1500")))
                .isEqualTo("1.500,00");
    }

    @Test
    void putsThePercentSignImmediatelyBeforeTheNumber() {
        Assertions.assertThat(TurkishNumbers.percent(new BigDecimal("25"))).isEqualTo("%25");
        Assertions.assertThat(TurkishNumbers.percent(new BigDecimal("12.50"))).isEqualTo("%12,5");
        Assertions.assertThat(TurkishNumbers.percent(new BigDecimal("-1.25"))).isEqualTo("%-1,25");
    }

    @Test
    void writesCommercialMoneyWithoutSpaces() {
        Assertions.assertThat(TurkishNumbers.moneyWords(new BigDecimal("650.35")))
                .isEqualTo("altıyüzelliTL,otuzbeşkr.");
        Assertions.assertThat(TurkishNumbers.commercial(new BigDecimal("650.35")))
                .isEqualTo("650,35 (altıyüzelliTL,otuzbeşkr.)");
        Assertions.assertThat(TurkishNumbers.moneyWords(new BigDecimal("1000")))
                .isEqualTo("binTL");
        Assertions.assertThat(TurkishNumbers.moneyWords(new BigDecimal("1500000")))
                .isEqualTo("birmilyonbeşyüzbinTL");
        Assertions.assertThat(TurkishNumbers.moneyWords(new BigDecimal("0")))
                .isEqualTo("sıfırTL");
    }

    @Test
    void gridTextUsesTheSameMoneyAndQuantityNotation() {
        Assertions.assertThat(GridTexts.money(new BigDecimal("1500000")))
                .isEqualTo("1.500.000,00 ₺");
        Assertions.assertThat(GridTexts.quantity(new BigDecimal("12500.50")))
                .isEqualTo("12.500,5");
        Assertions.assertThat(GridTexts.quantity(null)).isEmpty();
        Assertions.assertThat(GridTexts.money(null)).isEmpty();
    }
}
