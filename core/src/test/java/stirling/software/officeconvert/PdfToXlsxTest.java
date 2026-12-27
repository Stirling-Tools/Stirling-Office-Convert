package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfToXlsxTest {

    @TempDir static Path dir;
    static Path pdf;

    @BeforeAll
    static void makePdf() throws IOException {
        pdf = SpreadsheetPdfs.report(dir, 0);
    }

    private static Map<String, byte[]> convert(PdfToXlsx.Options options) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PdfToXlsx.convert(doc, out, options);
        }
        return SpreadsheetPdfs.parts(out.toByteArray());
    }

    @Test
    void aRuledBoxHoldingOnlyACaptionKeepsTheCaption() throws IOException {
        Path boxed = dir.resolve("boxed.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                SpreadsheetPdfs.text(cs, SpreadsheetPdfs.BOLD, 14, 60, 780, "Group test");
                float[] cols = {60, 140, 220, 300, 380, 460};
                float top = 740;
                float rowH = 60;
                for (int r = 0; r <= 3; r++) {
                    cs.moveTo(cols[0], top - r * rowH);
                    cs.lineTo(cols[cols.length - 1], top - r * rowH);
                }
                for (float x : cols) {
                    cs.moveTo(x, top);
                    cs.lineTo(x, top - 3 * rowH);
                }
                cs.stroke();
                SpreadsheetPdfs.text(cs, SpreadsheetPdfs.REGULAR, 10, 64, top - 14,
                        "Nested inner group sees the transparent backdrop behind every rectangle here");
            }
            doc.save(boxed.toFile());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(boxed.toFile())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults());
        }
        String strings = SpreadsheetPdfs.part(SpreadsheetPdfs.parts(out.toByteArray()), "xl/sharedStrings.xml");
        assertTrue(strings.contains("transparent backdrop"), strings);
    }

    private static boolean number(String sheet, String value) {
        return Pattern.compile("<c r=\"[A-Z]+[0-9]+\"( s=\"[0-9]+\")?><v>" + Pattern.quote(value) + "</v>").matcher(sheet).find();
    }

    @Test
    void aSheetPerPageWithTheTableTyped() throws IOException {
        Map<String, byte[]> parts = convert(PdfToXlsx.Options.defaults());
        String book = SpreadsheetPdfs.part(parts, "xl/workbook.xml");
        assertTrue(book.contains("<sheet name=\"Page 1\"") && book.contains("<sheet name=\"Page 2\""), book);
        assertTrue(book.contains("<definedName name=\"Page1_Table1\">"), book);
        String sheet = SpreadsheetPdfs.part(parts, "xl/worksheets/sheet1.xml");
        assertTrue(number(sheet, "1250"), "units as a number");
        assertTrue(number(sheet, "12400.5"), "an amount as a number");
        assertTrue(number(sheet, "-1250"), "a bracketed amount as a negative");
        assertTrue(number(sheet, "0.125"), "a percentage as a fraction");
        assertTrue(number(sheet, "-0.03"), "a bracketed percentage as a negative");
        assertTrue(number(sheet, "45296"), "a date as its serial");
        String strings = SpreadsheetPdfs.part(parts, "xl/sharedStrings.xml");
        for (String text : new String[] {"Sales report 0", "Region", "02134", "90210", "Notes: shares are of national revenue"}) {
            assertTrue(strings.contains(text), text);
        }
        assertFalse(strings.contains("1,250"), "no number left as text");
        String styles = SpreadsheetPdfs.part(parts, "xl/styles.xml");
        assertTrue(styles.contains("formatCode=\"&quot;$&quot;#,##0.00;(&quot;$&quot;#,##0.00)\""), styles);
        assertTrue(SpreadsheetPdfs.part(parts, "xl/worksheets/sheet2.xml").contains("<row r=\"1\""));
        assertTrue(strings.contains("Commentary"));
    }

    @Test
    void theHeaderRowIsBold() throws IOException {
        Map<String, byte[]> parts = convert(PdfToXlsx.Options.defaults());
        String sheet = SpreadsheetPdfs.part(parts, "xl/worksheets/sheet1.xml");
        String strings = SpreadsheetPdfs.part(parts, "xl/sharedStrings.xml");
        int region = index(strings, "Region");
        Matcher m = Pattern.compile("<c r=\"A[0-9]+\" s=\"([0-9]+)\" t=\"s\"><v>" + region + "</v>").matcher(sheet);
        assertTrue(m.find(), "Region cell");
        String styles = SpreadsheetPdfs.part(parts, "xl/styles.xml");
        String xf = styles.substring(styles.indexOf("<cellXfs")).split("<xf ")[Integer.parseInt(m.group(1)) + 1];
        int font = Integer.parseInt(xf.replaceAll("(?s).*fontId=\"([0-9]+)\".*", "$1"));
        String fontXml = styles.substring(styles.indexOf("<fonts")).split("<font>")[font + 1];
        assertTrue(fontXml.startsWith("<b/>"), fontXml);
    }

    private static int index(String strings, String text) {
        String[] items = strings.split("<si>");
        for (int i = 1; i < items.length; i++) {
            if (items[i].contains(">" + text + "<")) {
                return i - 1;
            }
        }
        throw new AssertionError(text + " not shared");
    }

    @Test
    void optionsChangeTheLayout() throws IOException {
        Map<String, byte[]> tables = convert(PdfToXlsx.Options.defaults().withSheets(PdfToXlsx.Sheets.TABLE));
        String book = SpreadsheetPdfs.part(tables, "xl/workbook.xml");
        assertEquals(1, book.split("<sheet ").length - 1, "a sheet per table only");
        assertFalse(SpreadsheetPdfs.part(tables, "xl/sharedStrings.xml").contains("Commentary"), "text outside tables left out");

        Map<String, byte[]> single = convert(PdfToXlsx.Options.defaults().withSheets(PdfToXlsx.Sheets.SINGLE));
        String singleBook = SpreadsheetPdfs.part(single, "xl/workbook.xml");
        assertEquals(1, singleBook.split("<sheet ").length - 1);
        assertTrue(SpreadsheetPdfs.part(single, "xl/sharedStrings.xml").contains("Commentary"));

        PdfToXlsx.Options text = PdfToXlsx.Options.defaults().withTypedValues(false);
        assertTrue(SpreadsheetPdfs.part(convert(text), "xl/sharedStrings.xml").contains("1,250"), "typing off keeps text");
        Map<String, byte[]> untabled = convert(PdfToXlsx.Options.defaults().withTables(false));
        assertFalse(SpreadsheetPdfs.part(untabled, "xl/workbook.xml").contains("definedName"), "no tables looked for");

        Map<String, byte[]> second = convert(PdfToXlsx.Options.defaults().withPages(2, 2));
        assertTrue(SpreadsheetPdfs.part(second, "xl/workbook.xml").contains("<sheet name=\"Page 2\""));
        assertEquals(1, SpreadsheetPdfs.part(second, "xl/workbook.xml").split("<sheet ").length - 1);
    }

    @Test
    void odsCarriesTheSameValues() throws IOException {
        Map<String, byte[]> parts = convert(PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.ODS));
        String content = SpreadsheetPdfs.part(parts, "content.xml");
        assertTrue(content.contains("table:name=\"Page 1\"") && content.contains("table:name=\"Page 2\""));
        assertTrue(content.contains("office:value-type=\"float\" office:value=\"1250\""), "units");
        assertTrue(content.contains("office:value-type=\"percentage\" office:value=\"0.125\""), "share");
        assertTrue(content.contains("office:date-value=\"2024-01-05\""), "date");
        assertTrue(content.contains("table:named-range table:name=\"Page1_Table1\""));
        assertTrue(parts.containsKey("META-INF/manifest.xml"));
    }

    @Test
    void csvHoldsTheTablesAsCellValues() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV));
        }
        String csv = out.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.contains("Region") && csv.contains("1,250") && csv.contains("\r\n"), csv);
        assertFalse(csv.contains("Sales report 0"), "only the tables, not the page text");
        assertEquals(PdfToXlsx.Format.CSV, PdfToXlsx.Format.of(Path.of("out.CSV")));
    }

    @Test
    void csvOnOneSheetStillHoldsOnlyTheTables() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV)
                    .withSheets(PdfToXlsx.Sheets.SINGLE));
        }
        String csv = out.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.contains("Region") && csv.contains("1,250"), csv);
        assertFalse(csv.contains("Commentary"), csv);
    }

    private static String continuedTableCsv(String name, String[]... firstRows) throws IOException {
        Path file = dir.resolve(name + ".pdf");
        try (PDDocument doc = new PDDocument()) {
            for (int p = 0; p < 2; p++) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                float[] cols = {60, 180, 300, 420};
                int rows = 28;
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    if (firstRows.length > 1) {
                        // Level with page 1, two like rows would pass for a running header.
                        cs.transform(org.apache.pdfbox.util.Matrix.getTranslateInstance(0, -60 * p));
                    }
                    for (int r = 0; r <= rows; r++) {
                        cs.moveTo(cols[0], 800 - r * 25);
                        cs.lineTo(cols[3], 800 - r * 25);
                    }
                    for (float x : cols) {
                        cs.moveTo(x, 800);
                        cs.lineTo(x, 800 - rows * 25);
                    }
                    cs.stroke();
                    for (int r = 0; r < rows; r++) {
                        for (int c = 0; c < 3; c++) {
                            boolean first = r < firstRows.length;
                            String text = first ? firstRows[r][c] : (p * 100 + r) + "." + c + "5";
                            SpreadsheetPdfs.text(cs, first && firstRows.length > 1 ? SpreadsheetPdfs.BOLD
                                    : SpreadsheetPdfs.REGULAR, 10, cols[c] + 4, 784 - r * 25, text);
                        }
                    }
                }
            }
            doc.save(file.toFile());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(file.toFile())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV)
                    .withSheets(PdfToXlsx.Sheets.SINGLE));
        }
        return out.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void aDataRowThatStartsTwoPagesIsKeptOnBoth() throws IOException {
        String csv = continuedTableCsv("same-figures", new String[] {"31.90", "0.01", "0.40"});
        assertEquals(2, csv.split("31\\.90?,", -1).length - 1, csv);
    }

    @Test
    void anEntryThatStartsWithATimeOrDateIsKeptOnBothPages() throws IOException {
        String times = continuedTableCsv("same-times", new String[] {"07:45 - 08:15", "Arrival", "Hall"});
        assertEquals(2, times.split("Arrival", -1).length - 1, times);
        String dates = continuedTableCsv("same-dates", new String[] {"2024-03-01", "Arrival", "Hall"});
        assertEquals(2, dates.split("Arrival", -1).length - 1, dates);
        String headed = continuedTableCsv("headed-dates", new String[] {"Arrival", "31/12/2023", "31/12/2022"});
        assertEquals(1, headed.split("Arrival", -1).length - 1, headed);
    }

    @Test
    void aRepeatedHeadingIsDroppedWithoutTheEntryUnderIt() throws IOException {
        String csv = continuedTableCsv("headed-entry", new String[] {"When", "What", "Where"},
                new String[] {"2024-03-01", "Arrival", "Hall"});
        assertEquals(1, csv.split("When", -1).length - 1, csv);
        assertEquals(2, csv.split("Arrival", -1).length - 1, csv);
    }

    @Test
    void aHeadingRepeatedOnTheNextPageIsWrittenOnce() throws IOException {
        String words = continuedTableCsv("headed", new String[] {"Region", "Units", "Share"});
        assertEquals(1, words.split("Region", -1).length - 1, words);
        String years = continuedTableCsv("headed-years", new String[] {"Region", "2023", "2024"});
        assertEquals(1, years.split("Region", -1).length - 1, years);
    }

    @Test
    void theFormatFollowsTheFileName() throws IOException {
        assertEquals(PdfToXlsx.Format.ODS, PdfToXlsx.Format.of(Path.of("out.ODS")));
        assertEquals(PdfToXlsx.Format.XLSX, PdfToXlsx.Format.of(Path.of("out.xlsx")));
        assertFalse(PdfToXlsx.Options.defaults().withPassword("secret").toString().contains("secret"));
        Path ods = dir.resolve("named.ods");
        PdfToXlsx.convert(pdf, ods, PdfToXlsx.Options.defaults());
        assertTrue(SpreadsheetPdfs.parts(Files.readAllBytes(ods)).containsKey("content.xml"), "an .ods target gets ODS");
        Path xlsx = dir.resolve("named.xlsx");
        PdfToXlsx.convert(pdf, xlsx, PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.ODS));
        assertTrue(SpreadsheetPdfs.parts(Files.readAllBytes(xlsx)).containsKey("xl/workbook.xml"), "an .xlsx target gets XLSX");
    }
}
