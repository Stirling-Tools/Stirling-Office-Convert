package stirling.software.officeconvert.topdf.rtf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class CodePagesTest {

    private static final int[] FONT_CHARSETS = {0, 1, 2, 77, 78, 79, 80, 81, 83, 84, 85, 86, 88, 89, 128, 129, 130,
        134, 136, 161, 162, 163, 177, 178, 179, 180, 181, 186, 204, 222, 238, 254, 255};

    // What this Java runtime offers, so the test holds on a runtime with fewer or more charsets.
    private static Charset runtime(String name) {
        return Charset.isSupported(name) ? Charset.forName(name) : null;
    }

    @Test
    void codePagesGiveTheRuntimeCharsetOrNothingOnEveryCall() {
        for (int call = 0; call < 3; call++) {
            assertEquals(runtime("windows-1250"), CodePages.forCodePage(1250));
            assertEquals(runtime("windows-1256"), CodePages.forCodePage(1256));
            assertEquals(runtime("windows-31j"), CodePages.forCodePage(932));
            assertEquals(runtime("x-MacRoman"), CodePages.forCodePage(10000));
            assertEquals(runtime("x-MacJapanese"), CodePages.forCodePage(10001));
            assertEquals(runtime("x-MacChineseTrad"), CodePages.forCodePage(10002));
            assertEquals(runtime("x-MacKorean"), CodePages.forCodePage(10003));
            assertEquals(runtime("x-MacChineseSimp"), CodePages.forCodePage(10008));
            assertEquals(runtime("ISO-8859-2"), CodePages.forCodePage(28592));
            assertEquals(StandardCharsets.UTF_8, CodePages.forCodePage(65001));
            assertSame(CodePages.WINDOWS_1252, CodePages.forCodePage(1252));
            assertNull(CodePages.forCodePage(0));
            assertNull(CodePages.forCodePage(12345));
        }
    }

    @Test
    void fontCharsetsGiveTheRuntimeCharsetOrNothingOnEveryCall() {
        for (int call = 0; call < 3; call++) {
            assertSame(CodePages.WINDOWS_1252, CodePages.forCharset(0));
            assertEquals(runtime("x-MacRoman"), CodePages.forCharset(77));
            assertEquals(runtime("x-MacJapanese"), CodePages.forCharset(78));
            assertEquals(runtime("x-MacKorean"), CodePages.forCharset(79));
            assertEquals(runtime("x-MacChineseSimp"), CodePages.forCharset(80));
            assertEquals(runtime("x-MacChineseTrad"), CodePages.forCharset(81));
            assertEquals(runtime("windows-31j"), CodePages.forCharset(128));
            assertEquals(runtime("windows-1251"), CodePages.forCharset(204));
            assertEquals(runtime("windows-1250"), CodePages.forCharset(238));
            assertNull(CodePages.forCharset(1));
            assertNull(CodePages.forCharset(2));
        }
    }

    @Test
    void everyKnownNumberGivesTheSameAnswerFromManyThreads() {
        Charset[] pages = IntStream.rangeClosed(0, 66000).mapToObj(CodePages::forCodePage).toArray(Charset[]::new);
        Charset[] fonts = IntStream.of(FONT_CHARSETS).mapToObj(CodePages::forCharset).toArray(Charset[]::new);
        IntStream.range(0, 16).parallel().forEach(thread -> {
            for (int cp = 0; cp < pages.length; cp++) {
                assertSame(pages[cp], CodePages.forCodePage(cp), "code page " + cp);
            }
            for (int i = 0; i < fonts.length; i++) {
                assertSame(fonts[i], CodePages.forCharset(FONT_CHARSETS[i]), "font charset " + FONT_CHARSETS[i]);
            }
        });
    }

    @Test
    void textInAFontWhoseCodePageJavaLacksReadsInTheDocumentCodePage() throws IOException {
        Charset mac = runtime("x-MacJapanese");
        Charset ansi = runtime("windows-1250");
        Charset used = mac != null ? mac : ansi != null ? ansi : CodePages.WINDOWS_1252;
        String word = new String(new byte[] {(byte) 0xC8, 'a', 'j'}, used);
        StringBuilder rtf = new StringBuilder(
                "{\\rtf1\\ansi\\ansicpg1250\\deff0{\\fonttbl{\\f0\\fnil\\fcharset78 Osaka;}{\\f1\\fnil\\fcharset0 Arial;}}");
        for (int i = 0; i < 40; i++) {
            rtf.append("\\pard\\f0 \\'c8aj\\par\\pard\\f1 caf\\'e9\\par");
        }
        String b = RtfPackageTest.convert(rtf.append('}').toString()).body();
        assertEquals(40, b.split(">" + word + "<", -1).length - 1, b);
        assertEquals(40, b.split(">caf\u00e9<", -1).length - 1, b);
        assertTrue(b.contains("w:ascii=\"Osaka\""), b);
    }
}
