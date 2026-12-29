package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.extract.Warnings;

class OfficeConvertResultTest {

    private static final String[][] TABLE = {
        {"Item", "Count", "Price"}, {"Bolt", "12", "0.40"}, {"Washer", "30", "0.05"}, {"Bracket", "4", "2.75"}};
    private static final float[] COLUMNS = {72, 220, 340, 460};

    @TempDir Path dir;

    @Test
    void aCleanConversionReportsItsPagesAndNothingLeftOut() throws IOException {
        Path pdf = dir.resolve("clean.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(72, 700);
                cs.showText("Quarterly figures");
                cs.endText();
            }
            doc.save(pdf.toFile());
        }
        assertEquals(new OfficeConvert.Result(1, List.of(), false),
                OfficeConvert.convertWithResult(pdf, dir.resolve("clean.docx")));
    }

    @Test
    void aTableReportsItsCellsWithAValueInEveryWorkbookFormat() throws IOException {
        Path pdf = dir.resolve("table.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float top = 700;
                float rowHeight = 22;
                cs.setLineWidth(0.6f);
                for (int r = 0; r <= TABLE.length; r++) {
                    cs.moveTo(COLUMNS[0], top - r * rowHeight);
                    cs.lineTo(COLUMNS[3], top - r * rowHeight);
                }
                for (float x : COLUMNS) {
                    cs.moveTo(x, top);
                    cs.lineTo(x, top - TABLE.length * rowHeight);
                }
                cs.stroke();
                for (int r = 0; r < TABLE.length; r++) {
                    for (int c = 0; c < 3; c++) {
                        cs.beginText();
                        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                        cs.newLineAtOffset(COLUMNS[c] + 5, top - r * rowHeight - 15);
                        cs.showText(TABLE[r][c]);
                        cs.endText();
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        OfficeConvert.Settings perTable = OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE);
        for (String name : List.of("table.xlsx", "table.ods", "table.csv")) {
            assertEquals(12, OfficeConvert.convertWithResult(pdf, dir.resolve(name), perTable).cells(), name);
        }
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            for (OfficeConvert.Format format : List.of(OfficeConvert.Format.XLSX, OfficeConvert.Format.ODS,
                    OfficeConvert.Format.CSV)) {
                OfficeConvert.Result streamed = OfficeConvert.convertWithResult(doc, new ByteArrayOutputStream(), format,
                        perTable);
                assertEquals(12, streamed.cells(), streamed::toString);
            }
            assertEquals(0, OfficeConvert.convertWithResult(doc, new ByteArrayOutputStream(), OfficeConvert.Format.DOCX,
                    perTable).cells());
        }
    }

    @Test
    void aPageWithoutATableReportsNoCellsWhenOnlyTablesAreKept() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(72, 700);
                cs.showText("The delivery arrived late and the driver left no note.");
                cs.endText();
            }
            OfficeConvert.Settings perTable = OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE);
            for (OfficeConvert.Format format : List.of(OfficeConvert.Format.XLSX, OfficeConvert.Format.ODS,
                    OfficeConvert.Format.CSV)) {
                OfficeConvert.Result none = OfficeConvert.convertWithResult(doc, new ByteArrayOutputStream(), format,
                        perTable);
                assertEquals(new OfficeConvert.Result(1, List.of(), false, 0), none);
            }
            // A sheet per page keeps every line of text, so it counts them too
            assertEquals(1, OfficeConvert.convertWithResult(doc, new ByteArrayOutputStream(), OfficeConvert.Format.XLSX,
                    OfficeConvert.Settings.defaults()).cells());
        }
    }

    @Test
    void anAttemptRunAgainForgetsTheCellsOfTheStoppedOne() {
        try (Warnings.Sink sink = Warnings.open()) {
            Warnings.cells(7);
            assertEquals(7, sink.cells());
            sink.reset();
            assertEquals(0, sink.cells());
        }
    }

    @Test
    void aPictureThatCannotBeDecodedMakesTheResultPartial() throws IOException {
        Path pdf = dir.resolve("broken-picture.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            COSStream s = doc.getDocument().createCOSStream();
            s.setItem(COSName.SUBTYPE, COSName.IMAGE);
            s.setInt(COSName.WIDTH, 10);
            s.setInt(COSName.HEIGHT, 10);
            s.setInt(COSName.BITS_PER_COMPONENT, 8);
            s.setItem(COSName.COLORSPACE, COSName.DEVICEGRAY);
            s.setItem(COSName.FILTER, COSName.DCT_DECODE);
            s.setItem(COSName.DECODE, COSArray.ofCOSIntegers(List.of(1, 0)));
            try (OutputStream raw = s.createRawOutputStream()) {
                raw.write(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xC0, 0, 11, 8, 0, 10, 0, 10, 1, 1, 0x11,
                    0, (byte) 0xFF, (byte) 0xD9});
            }
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(new PDImageXObject(new PDStream(s), null), 72, 400, 200, 200);
            }
            doc.save(pdf.toFile());
        }
        OfficeConvert.Result broken = OfficeConvert.convertWithResult(pdf, dir.resolve("broken.docx"));
        assertTrue(broken.partial());
        assertEquals(1, broken.pages());
        assertTrue(broken.warnings().stream().anyMatch(w -> w.startsWith("Image left out")), broken::toString);
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            OfficeConvert.Result streamed = OfficeConvert.convertWithResult(doc, new ByteArrayOutputStream(),
                    OfficeConvert.Format.ODT, OfficeConvert.Settings.defaults());
            assertTrue(streamed.partial(), streamed::toString);
        }
    }
}
