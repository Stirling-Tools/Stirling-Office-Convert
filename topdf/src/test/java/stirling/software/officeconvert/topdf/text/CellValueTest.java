package stirling.software.officeconvert.topdf.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

class CellValueTest {

    static String shown(String field) {
        CellValue v = CellValue.of(field);
        assertTrue(v.number(), field);
        return v.text();
    }

    static void text(String field) {
        CellValue v = CellValue.of(field);
        assertFalse(v.number(), field);
        assertEquals(field, v.text());
    }

    @Test
    void plainNumbersAreShownTheWayLibreOfficeShowsThem() {
        assertEquals("42", shown("42"));
        assertEquals("123", shown("00123"));
        assertEquals("5", shown("+5"));
        assertEquals("7", shown(" 7 "));
        assertEquals("0.5", shown(".5"));
        assertEquals("5", shown("5."));
        assertEquals("2.5", shown("2.50"));
        assertEquals("1234567", shown("1,234,567"));
        assertEquals("-1234", shown("-1,234"));
        assertEquals("12345.67", shown("12,345.67"));
        assertEquals("0", shown("-0"));
    }

    @Test
    void scientificAndLongNumbersFollowTheGeneralFormat() {
        assertEquals("15000000000", shown("1.5E+10"));
        assertEquals("1000000000000000", shown("1e15"));
        assertEquals("1234567890123456", shown("1234567890123456"));
        assertEquals("1E+016", shown("1e16"));
        assertEquals("1.23456789012346E+016", shown("12345678901234567"));
        assertEquals("9.00719925474099E+015", shown("9007199254740993"));
        assertEquals("1234567890123.46", shown("1234567890123.4567"));
        assertEquals("0.123456789012346", shown("0.1234567890123456"));
        assertEquals("0.3", shown("0.30000000000000004"));
        assertEquals("0.000000001", shown("1e-9"));
        assertEquals("1E-10", shown("1e-10"));
        assertEquals("1.5E-12", shown("1.5e-12"));
        assertEquals("1E+300", shown("1e300"));
        assertEquals("-1.5E+017", shown("-1.5e17"));
        assertEquals("1000000000000000", shown("999999999999999.9"));
    }

    @Test
    void numbersTooSmallForFifteenDigitsKeepTheirExactValue() {
        assertEquals("4.94065645841247E-324", shown("4.9e-324"));
        assertEquals("9.99988867182683E-321", shown("1e-320"));
        assertEquals("9.99999999999997E-311", shown("1e-310"));
        assertEquals("2.2250738585072E-308", shown("2.2250738585072014e-308"));
        assertEquals("1E-300", shown("1e-300"));
    }

    @Test
    void numbersEitherSideOfAPowerOfTenRoundTheSameWay() {
        assertEquals("1", shown("0.9999999999999999"));
        assertEquals("0.999999999999999", shown("0.999999999999999"));
        assertEquals("1", shown("1.0000000000000002"));
        assertEquals("1.00000000000001", shown("1.00000000000001"));
        assertEquals("1E-10", shown("9.999999999999999e-11"));
        assertEquals("0.000000001", shown("9.999999999999999e-10"));
        assertEquals("9.99999999999999E-10", shown("9.99999999999999e-10"));
        assertEquals("1.79769313486232E+308", shown("1.7976931348623157e308"));
    }

    @Test
    void theShortFormMatchesTheExactValueRoundedToFifteenDigits() {
        SplittableRandom random = new SplittableRandom(15);
        for (int i = 0; i < 50_000; i++) {
            sameAsExact(Double.longBitsToDouble(random.nextLong()));
            sameAsExact(Double.longBitsToDouble(random.nextLong() >>> (12 + random.nextInt(52))));
            sameAsExact((random.nextLong() >> random.nextInt(64)) / Math.pow(10, random.nextInt(19)));
            long digits = (long) Math.pow(10, 14 + random.nextInt(3)) * (1 + random.nextInt(9));
            sameAsExact(Double.parseDouble((digits + random.nextInt(-3, 4)) + "E" + random.nextInt(-330, 300)));
        }
        for (int k = -323; k <= 308; k++) {
            double up = Double.parseDouble("1E" + k);
            double down = up;
            for (int i = 0; i < 20; i++) {
                sameAsExact(up);
                sameAsExact(-down);
                up = Math.nextUp(up);
                down = Math.nextDown(down);
            }
        }
    }

    private static final MathContext FIFTEEN = new MathContext(15, RoundingMode.HALF_UP);

    // The slow way: the binary value written out in full, then rounded
    private static void sameAsExact(double v) {
        if (!Double.isFinite(v) || v == Math.rint(v) && Math.abs(v) < 9007199254740992.0) {
            return;
        }
        BigDecimal exact = new BigDecimal(v).round(FIFTEEN);
        String shown = CellValue.general(v);
        int e = shown.indexOf('E');
        BigDecimal parsed = e < 0 ? new BigDecimal(shown)
                : new BigDecimal(shown.substring(0, e)).scaleByPowerOfTen(Integer.parseInt(shown.substring(e + 1)));
        assertEquals(0, exact.compareTo(parsed), () -> Double.toString(v) + " shown as " + shown);
    }

    @Test
    void anythingElseStaysText() {
        for (String s : new String[] {"1,00", "1,2345", "-1,5", "1 000", "1e", "e5", "1.2.3", "--5", "$12.50", "45%",
                "(12)", "TRUE", "inf", "NaN", "0x1F", "1/2", "1e309", "=1+2", "+1+1", "@cmd", "03/04/2021", "14:05"}) {
            text(s);
        }
    }

    @Test
    void onlyValidIsoDatesAreAlignedAsValues() {
        assertEquals("2026-09-30", shown("2026-09-30"));
        assertEquals("2026-09-30T14:05:00", shown("2026-09-30T14:05:00"));
        for (String s : new String[] {"2026-02-30", "2026-9-3", "2026-09-30T14:05", "2026-09-30T14:05:00Z",
                "2026-09-30 14:05:00", "2026-09-30T25:00:00", "0000-01-01"}) {
            text(s);
        }
    }

    @Test
    void besideSemicolonsAValueWithACommaIsShownAsWritten() {
        for (String f : new String[] {"1,50", "0,125", "1.234,56", "-12,5", "1,234,567", "1,234.5"}) {
            assertEquals(new CellValue(f, true), CellValue.of(f, ';'), f);
        }
        assertEquals(new CellValue("1,5", true), CellValue.of(" 1,5 ", ';'));
        assertEquals(new CellValue("Doe, John", false), CellValue.of("Doe, John", ';'));
        assertEquals(new CellValue("1,2,3", false), CellValue.of("1,2,3", ';'));
        assertEquals(new CellValue("2.5", true), CellValue.of("2.50", ';'));
        assertEquals(new CellValue("1234", true), CellValue.of("1,234", ','));
        assertEquals(new CellValue("1234", true), CellValue.of("1,234", '\t'));
    }
}
