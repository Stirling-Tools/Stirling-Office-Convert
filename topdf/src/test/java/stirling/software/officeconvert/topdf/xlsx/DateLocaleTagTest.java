package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class DateLocaleTagTest {

    private static final double MARCH_15 = 45000;

    private static final double MARCH_5 = 44990;

    private static final double JANUARY_15 = 44941;

    private static final double SEPTEMBER_15 = 45184;

    private static String fmt(double value, String section) {
        return ExcelFormat.format(value, section, true, false);
    }

    @Test
    void anUnlistedRegionTakesTheNamesOfItsLanguage() {
        assertEquals("marzo", fmt(MARCH_15, "[$-2C0A]mmmm"));
        assertEquals("marzo", fmt(MARCH_15, "[$-240A]mmmm"));
        assertEquals("März", fmt(MARCH_15, "[$-1407]mmmm"));
        assertEquals("mercredi 15 mars 2023", fmt(MARCH_15, "[$-140C]dddd d mmmm yyyy"));
        assertEquals("miércoles, 15 de marzo de 2023", fmt(MARCH_15, "[$-2C0A]dddd, d \"de\" mmmm \"de\" yyyy"));
        assertEquals(fmt(MARCH_15, "[$-409]dddd, mmmm d"), fmt(MARCH_15, "[$-9]dddd, mmmm d"));
        assertEquals(fmt(SEPTEMBER_15, "[$-409]mmm"), fmt(SEPTEMBER_15, "[$-C09]mmm"));
        assertEquals(fmt(JANUARY_15, "[$-407]mmmm"), fmt(JANUARY_15, "[$-1007]mmmm"));
    }

    @Test
    void chineseRegionsKeepTheirScript() {
        assertEquals(fmt(MARCH_15, "[$-404]dddd ddd mmmm"), fmt(MARCH_15, "[$-C04]dddd ddd mmmm"));
        assertEquals(fmt(MARCH_15, "[$-804]dddd ddd mmmm"), fmt(MARCH_15, "[$-1004]dddd ddd mmmm"));
        assertEquals(fmt(MARCH_15, "[$-804]dddd ddd mmmm"), fmt(MARCH_15, "[$-zh-SG]dddd ddd mmmm"));
        assertEquals(fmt(MARCH_15, "[$-404]dddd ddd mmmm"), fmt(MARCH_15, "[$-zh-HK]dddd ddd mmmm"));
        String simplified = fmt(MARCH_15, "[$-804]dddd ddd mmmm");
        assertNotEquals(simplified, fmt(MARCH_15, "[$-404]dddd ddd mmmm"));
        for (String tag : new String[] {"zh-Hans", "zh-Hans-CN", "zh-Hans-HK", "zh", "4", "7804"}) {
            assertEquals(simplified, fmt(MARCH_15, "[$-" + tag + "]dddd ddd mmmm"), tag);
        }
        for (String tag : new String[] {"zh-Hant", "zh-Hant-TW", "zh-MO", "7C04"}) {
            assertEquals(fmt(MARCH_15, "[$-404]dddd ddd mmmm"), fmt(MARCH_15, "[$-" + tag + "]dddd ddd mmmm"), tag);
        }
    }

    @Test
    void aLanguageTagNamesTheSameLocaleAsItsHexId() {
        assertEquals("März", fmt(MARCH_15, "[$-de-DE]mmmm"));
        assertEquals("März", fmt(MARCH_15, "[$-de]mmmm"));
        assertEquals("mercredi 15 mars 2023", fmt(MARCH_15, "[$-fr-FR]dddd d mmmm yyyy"));
        assertEquals("marzo", fmt(MARCH_15, "[$-es-AR]mmmm"));
        assertEquals(fmt(MARCH_15, "[$-406]dddd d. mmmm"), fmt(MARCH_15, "[$-da]dddd d. mmmm"));
        assertEquals(fmt(MARCH_15, "[$-411]dddd mmmm"), fmt(MARCH_15, "[$-ja-JP-x-gannen]dddd mmmm"));
        assertEquals(fmt(SEPTEMBER_15, "[$-809]dddd mmm"), fmt(SEPTEMBER_15, "[$-en-GB]dddd mmm"));
        assertEquals(fmt(SEPTEMBER_15, "[$-C09]dddd mmm"), fmt(SEPTEMBER_15, "[$-en-AU]dddd mmm"));
        assertEquals(fmt(JANUARY_15, "[$-C07]mmmm"), fmt(JANUARY_15, "[$-de-AT]mmmm"));
        assertEquals(fmt(JANUARY_15, "[$-C07]mmmm"), fmt(JANUARY_15, "[$-de-AT,1]mmmm"));
        assertEquals(fmt(MARCH_15, "[$-816]dddd, d mmm"), fmt(MARCH_15, "[$-pt-PT]dddd, d mmm"));
    }

    @Test
    void sysdateAndSystimeTagsAreTheSystemFormats() {
        assertEquals("Sunday, March 5, 2023", fmt(MARCH_5, "[$-x-sysdate]dddd, mmmm dd, yyyy"));
        assertEquals(fmt(MARCH_5, "[$-F800]dddd, mmmm dd, yyyy"), fmt(MARCH_5, "[$-X-SysDate]dddd, mmmm dd, yyyy"));
        assertEquals("6:00:00 PM", fmt(0.75, "[$-x-systime]hh:mm:ss"));
        assertEquals(fmt(0.75, "[$-F400]hh:mm:ss"), fmt(0.75, "[$-x-systime]hh:mm:ss"));
        assertEquals("5.00", fmt(5, "[$-x-sysdate]0.00"));
        assertEquals("5.00", fmt(5, "[$-x-systime]0.00"));
        assertEquals("5.00", fmt(5, "[$-F800]0.00"));
    }

    @Test
    void anUnlistedLanguageKeepsTheEnglishNames() {
        assertEquals("March", fmt(MARCH_15, "[$-41A]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-81A]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-403]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-hr-HR]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-ca]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-x-other]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-400]mmmm"));
        assertEquals("March", fmt(MARCH_15, "[$-]mmmm"));
    }
}
