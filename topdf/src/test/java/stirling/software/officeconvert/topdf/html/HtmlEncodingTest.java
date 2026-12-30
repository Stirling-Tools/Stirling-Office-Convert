package stirling.software.officeconvert.topdf.html;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class HtmlEncodingTest {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private static final Pattern RUN_TEXT = Pattern.compile("<w:t[^>]*>([^<]*)</w:t>");

    private static final byte[] UTF8_MARK = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private static final String WESTERN = "Caf\u00e9 \u201cquoted\u201d \u20ac5 na\u00efve";

    @TempDir
    Path dir;

    private int files;

    static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    static byte[] page(String head, byte[] words) {
        return join(ascii("<html><head>" + head + "</head><body><p>"), words, ascii("</p></body></html>"));
    }

    static byte[] labelled(String label, byte[] words) {
        return page("<meta charset=\"" + label + "\">", words);
    }

    /** The words the page lays out, read from the Word package so that no font decides what survives. */
    String words(byte[] html) throws IOException {
        Path in = Files.write(dir.resolve("page" + files++ + ".html"), html);
        ByteArrayOutputStream docx = new ByteArrayOutputStream();
        HtmlDocument.write(in, docx);
        StringBuilder text = new StringBuilder();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx.toByteArray()))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (e.getName().equals("word/document.xml")) {
                    Matcher m = RUN_TEXT.matcher(new String(zip.readAllBytes(), StandardCharsets.UTF_8));
                    while (m.find()) {
                        text.append(m.group(1));
                    }
                }
            }
        }
        return text.toString().replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&");
    }

    String pdfText(String name, byte[] html) throws IOException {
        Path in = Files.write(dir.resolve(name), html);
        Path out = dir.resolve(name + ".pdf");
        OfficeToPdf.convert(in, out, OfficeToPdf.Options.defaults().timeout(Duration.ofMinutes(2)));
        try (PDDocument doc = Loader.loadPDF(out.toFile())) {
            return new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void aPageThatNamesNoEncodingAndIsNotUtf8IsWindows1252() throws IOException {
        byte[] html = page("<title>t</title>", WESTERN.getBytes(WINDOWS_1252));
        assertEquals(WESTERN, words(html));
        String pdf = pdfText("undeclared.html", html);
        assertTrue(pdf.contains("Caf\u00e9") && pdf.contains("\u201cquoted\u201d") && pdf.contains("\u20ac5")
                && pdf.contains("na\u00efve"), pdf);
        // a charset on another tag says nothing about the page
        assertEquals(WESTERN, words(page("<script charset=\"utf-8\"></script>", WESTERN.getBytes(WINDOWS_1252))));
        assertEquals(WESTERN, words(page("", join(ascii("<form accept-charset=\"utf-8\"></form>"),
                WESTERN.getBytes(WINDOWS_1252)))));
    }

    @Test
    void latin1AndAsciiLabelsAreWindows1252AsInABrowser() throws IOException {
        String text = "It\u2019s \u201cquoted\u201d \u2013 \u20ac5 \u2026 \u2122 caf\u00e9";
        byte[] html = page("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=iso-8859-1\">",
                text.getBytes(WINDOWS_1252));
        assertEquals(text, words(html));
        String pdf = pdfText("latin1.html", html);
        assertTrue(pdf.contains("It\u2019s") && pdf.contains("\u201cquoted\u201d") && pdf.contains("\u2013")
                && pdf.contains("\u20ac5") && pdf.contains("\u2026"), pdf);
        assertEquals(text, words(labelled("us-ascii", text.getBytes(WINDOWS_1252))));
        assertEquals(text, words(join(ascii("<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><html><body><p>"),
                text.getBytes(WINDOWS_1252), ascii("</p></body></html>"))));
    }

    @Test
    void turkishAndThaiIsoLabelsAreTheirWindowsCodePages() throws IOException {
        String turkish = "T\u00fcrk\u00e7e \u011f\u0131\u015f \u201cq\u201d \u20ac";
        assertEquals(turkish, words(labelled("iso-8859-9", turkish.getBytes(Charset.forName("windows-1254")))));
        String thai = "\u0e44\u0e17\u0e22 \u201cq\u201d \u20ac";
        assertEquals(thai, words(labelled("tis-620", thai.getBytes(Charset.forName("x-windows-874")))));
        assertEquals(thai, words(labelled("iso-8859-11", thai.getBytes(Charset.forName("x-windows-874")))));
    }

    @Test
    void eastAsianLabelsAreTheirWindowsSupersets() throws IOException {
        String chinese = "\u4e2d\u6587 \u9555 \u55c6";
        assertEquals(chinese, words(labelled("gb2312", chinese.getBytes(Charset.forName("GBK")))));
        String japanese = "\u65e5\u672c \u2460 \u3231";
        assertEquals(japanese, words(labelled("shift_jis", japanese.getBytes(Charset.forName("windows-31j")))));
        String korean = "\ud55c\uae00 \ub620 \ubdc1";
        assertEquals(korean, words(labelled("euc-kr", korean.getBytes(Charset.forName("x-windows-949")))));
        String taiwanese = "\u4e2d\u6587 \u6e2c\u8a66";
        assertEquals(taiwanese, words(labelled("big5", taiwanese.getBytes(Charset.forName("Big5")))));
    }

    @Test
    void aLabelOnlyBrowsersKnowIsStillUsed() throws IOException {
        String hebrew = "\u05e9\u05dc\u05d5\u05dd abc";
        assertEquals(hebrew, words(labelled("iso-8859-8-i", hebrew.getBytes(Charset.forName("ISO-8859-8")))));
        String chinese = "\u4e2d\u6587 \u6e2c\u8a66";
        assertEquals(chinese, words(labelled("x-x-big5", chinese.getBytes(Charset.forName("Big5")))));
        assertEquals(WESTERN, words(labelled("no-such-encoding", WESTERN.getBytes(WINDOWS_1252))));
        assertEquals(WESTERN, words(page("<meta http-equiv=\"Content-Type\" content=\"text/html\">",
                WESTERN.getBytes(WINDOWS_1252))));
        // a label further down than the parser looks for one
        String russian = "\u041f\u0440\u0438\u0432\u0435\u0442";
        String late = "<style>" + "p{color:black}".repeat(600) + "</style><meta charset=\"windows-1251\">";
        assertEquals(russian, words(page(late, russian.getBytes(Charset.forName("windows-1251")))));
        // the label is wrong and the bytes are sound UTF-8
        assertEquals(WESTERN, words(labelled("x-user-defined", WESTERN.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void utf16NamedInsideAPageReadAsAsciiIsUtf8() throws IOException {
        byte[] utf8 = WESTERN.getBytes(StandardCharsets.UTF_8);
        assertEquals(WESTERN, words(labelled("utf-16", utf8)));
        assertEquals(WESTERN, words(page("<meta http-equiv=Content-Type content=\"text/html; charset=unicode\">",
                utf8)));
        assertEquals(WESTERN, words(join(ascii("<?xml version=\"1.0\" encoding=\"utf-16\"?><html><body><p>"), utf8,
                ascii("</p></body></html>"))));
        assertEquals(WESTERN, words(labelled("utf-16le", WESTERN.getBytes(WINDOWS_1252))));
    }

    @Test
    void utf8PagesAreReadAsBefore() throws IOException {
        byte[] utf8 = WESTERN.getBytes(StandardCharsets.UTF_8);
        assertEquals(WESTERN, words(page("", utf8)));
        assertEquals(WESTERN, words(labelled("utf-8", utf8)));
        assertEquals(WESTERN, words(join(UTF8_MARK, page("", utf8))));
        assertEquals(WESTERN, words(join(UTF8_MARK, labelled("iso-8859-1", utf8))), "a byte order mark wins");
        assertEquals(WESTERN, words(page("", join(ascii("<form accept-charset=\"iso-8859-1\"></form>"), utf8))));
        assertEquals("plain", words(page("", ascii("plain"))));
        byte[] wide = ("\ufeff<html><head><meta charset=\"unicode\"></head><body><p>" + WESTERN + "</p></body></html>")
                .getBytes(StandardCharsets.UTF_16LE);
        assertEquals(WESTERN, words(wide));
    }

    @Test
    void oneDamagedByteDoesNotTurnAUtf8PageIntoAnotherEncoding() throws IOException {
        byte[] damaged = join(WESTERN.getBytes(StandardCharsets.UTF_8), new byte[] {' ', (byte) 0xE9, ' '},
                ascii("end"));
        for (byte[] html : new byte[][] {page("", damaged), labelled("utf-8", damaged)}) {
            String words = words(html);
            assertTrue(words.startsWith(WESTERN) && words.endsWith("end"), words);
            assertFalse(words.contains("\u00c3"), words);
        }
        // a page that says UTF-8 keeps it however many bytes are damaged
        String kept = words(labelled("utf-8", join(ascii("ab "), new byte[] {(byte) 0xE9, ' ', (byte) 0x93},
                ascii(" cd"))));
        assertTrue(kept.startsWith("ab ") && kept.endsWith(" cd") && !kept.contains("\u00e9"), kept);
    }

    @Test
    void utf8NamedByTheXmlLineOrALaterLabelIsKept() throws IOException {
        byte[] damaged = join("Caf\u00e9 ".getBytes(StandardCharsets.UTF_8), new byte[] {(byte) 0xE9, ' ', (byte) 0x93},
                ascii(" end"));
        byte[] xml = ascii("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        for (byte[] html : new byte[][] {join(xml, page("", damaged)),
                page("<meta charset=\"bogus\"><meta charset=\"utf-8\">", damaged)}) {
            String words = words(html);
            assertTrue(words.startsWith("Caf\u00e9 ") && words.endsWith(" end"), words);
        }
        String russian = "\u041f\u0440\u0438\u0432\u0435\u0442";
        assertEquals(russian, words(page("<meta charset=\"bogus\"><meta charset=\"windows-1251\">",
                russian.getBytes(Charset.forName("windows-1251")))));
    }

    @Test
    void theFirstKnownLabelWinsOverALaterOne() throws IOException {
        String hebrew = "\u05e9\u05dc\u05d5\u05dd abc";
        assertEquals(hebrew, words(page("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=iso-8859-8-i\">"
                + "<meta charset=\"windows-1251\">", hebrew.getBytes(Charset.forName("ISO-8859-8")))));
        assertEquals(WESTERN, words(page("<meta charset=\"iso-8859-1\"><meta charset=\"windows-1251\">",
                WESTERN.getBytes(WINDOWS_1252))));
    }

    @Test
    void placeholdersFromMailNameNoEncoding() throws IOException {
        String russian = "\u041f\u0440\u0438\u0432\u0435\u0442";
        byte[] words = russian.getBytes(Charset.forName("windows-1251"));
        for (String label : new String[] {"unknown", "Default", "x-unknown", "unknown-8bit", "8bit", "ansi"}) {
            assertEquals(russian, words(page("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=" + label
                    + "\"><meta charset=\"windows-1251\">", words)), label);
            assertEquals(WESTERN, words(labelled(label, WESTERN.getBytes(WINDOWS_1252))), label);
            assertEquals(WESTERN, words(labelled(label, WESTERN.getBytes(StandardCharsets.UTF_8))), label);
        }
    }

    @Test
    void namesDecoratedAsInMailNameNoEncoding() throws IOException {
        byte[] utf8 = WESTERN.getBytes(StandardCharsets.UTF_8);
        for (String label : new String[] {"gb2312_charset", "big5*en", "'x-x-big5'", "not a name", " "}) {
            assertEquals(WESTERN, words(page("<meta charset=\"" + label + "\"><meta charset=\"utf-8\">", utf8)), label);
            assertEquals(WESTERN, words(labelled(label, WESTERN.getBytes(WINDOWS_1252))), label);
        }
        String korean = "\ud55c\uae00";
        assertEquals(korean, words(labelled(" Korean ", korean.getBytes(Charset.forName("x-windows-949")))));
    }

    @Test
    void aLabelOnlyBrowsersKnowIsBelievedOverBytesThatLookLikeUtf8() throws IOException {
        byte[] both = {(byte) 0xC3, (byte) 0xA9};
        assertEquals("\u77c7", words(labelled("big5", both)));
        assertEquals("\u77c7", words(labelled("x-x-big5", both)));
        assertEquals("\u00e9", words(labelled("x-user-defined", both)));
        assertEquals("\u00e9", words(page("", both)));
    }

    @Test
    void bytesThatOnlyLookLikeUtf8AreNotCountedAsSound() throws IOException {
        // ED A0 80 would be half of a surrogate pair, which UTF-8 does not have
        String price = "Recib\u00ed\u00a0\u20ac20";
        assertEquals(price, words(page("", price.getBytes(WINDOWS_1252))));
        assertEquals(price, words(page("", price.getBytes(StandardCharsets.UTF_8))));
        int[][] bad = {{0xE0, 0x9F, 0x80}, {0xED, 0xA0, 0x80}, {0xF0, 0x8F, 0x80, 0x80}, {0xF4, 0x90, 0x80, 0x80}};
        int[][] good = {{0xE0, 0xA0, 0x80}, {0xED, 0x9F, 0xBF}, {0xF0, 0x90, 0x80, 0x80}, {0xF4, 0x8F, 0xBF, 0xBF}};
        for (int i = 0; i < bad.length; i++) {
            assertFalse(HtmlEncoding.mostlyUtf8(bytes(bad[i])), "bad " + i);
            assertTrue(HtmlEncoding.mostlyUtf8(bytes(good[i])), "good " + i);
        }
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    @Test
    void otherDeclaredEncodingsAreLeftAlone() throws IOException {
        String russian = "\u041f\u0440\u0438\u0432\u0435\u0442 \u043c\u0438\u0440";
        assertEquals(russian, words(labelled("windows-1251", russian.getBytes(Charset.forName("windows-1251")))));
        assertEquals(russian, words(labelled("koi8-r", russian.getBytes(Charset.forName("KOI8-R")))));
        String greek = "\u0395\u03bb\u03bb\u03b7\u03bd\u03b9\u03ba\u03ac";
        assertEquals(greek, words(labelled("iso-8859-7", greek.getBytes(Charset.forName("ISO-8859-7")))));
        String japanese = "\u65e5\u672c\u8a9e";
        assertEquals(japanese, words(labelled("euc-jp", japanese.getBytes(Charset.forName("EUC-JP")))));
    }
}
