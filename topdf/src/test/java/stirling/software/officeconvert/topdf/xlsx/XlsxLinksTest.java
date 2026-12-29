package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.poi.common.usermodel.HyperlinkType;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFHyperlink;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class XlsxLinksTest {

    private static final String WEB = "https://example.com/";

    record Link(int page, PDRectangle rect, String uri, int target) {}

    record Word(int page, float x, float y) {}

    record Pdf(int pages, List<Link> links, Map<String, Word> words) {

        boolean covers(Link link, String word) {
            Word w = words.get(word);
            assertNotNull(w, word + " in " + words.keySet());
            return w.page() == link.page() && link.rect().contains(w.x() + 0.5f, w.y() + 0.5f);
        }

        Link over(String word) {
            List<Link> hits = links.stream().filter(l -> covers(l, word)).toList();
            assertEquals(1, hits.size(), word + " in " + links);
            return hits.get(0);
        }

        List<Link> on(int page) {
            return links.stream().filter(l -> l.page() == page).toList();
        }
    }

    @TempDir
    Path dir;

    @Test
    void webAndMailLinksCoverTheirCells() throws IOException {
        Pdf pdf = convert("web.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            link(wb, cell(s, 0, 0, "WEBLINK"), HyperlinkType.URL, WEB);
            cell(s, 0, 1, "PLAIN");
            link(wb, cell(s, 1, 0, "MAILLINK"), HyperlinkType.EMAIL, "mailto:someone@example.com");
            link(wb, cell(s, 2, 0, "PARTLINK"), HyperlinkType.URL, "https://example.com/page").setLocation("part");
        });
        assertEquals(3, pdf.links().size(), pdf.links().toString());
        Link web = pdf.over("WEBLINK");
        assertEquals(WEB, web.uri());
        assertFalse(pdf.covers(web, "PLAIN"), web.toString());
        assertFalse(pdf.covers(web, "MAILLINK"), web.toString());
        assertTrue(web.rect().getWidth() < 120 && web.rect().getHeight() < 30, web.toString());
        assertEquals("mailto:someone@example.com", pdf.over("MAILLINK").uri());
        assertEquals("https://example.com/page#part", pdf.over("PARTLINK").uri());
    }

    @Test
    void aLinkOnAMergedCellCoversTheMerge() throws IOException {
        Pdf pdf = convert("merged.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            link(wb, cell(s, 0, 0, "MERGED"), HyperlinkType.URL, WEB);
            s.addMergedRegion(new CellRangeAddress(0, 1, 0, 2));
            link(wb, cell(s, 3, 0, "SINGLE"), HyperlinkType.URL, WEB);
        });
        assertEquals(2, pdf.links().size(), pdf.links().toString());
        PDRectangle merged = pdf.over("MERGED").rect();
        PDRectangle single = pdf.over("SINGLE").rect();
        assertEquals(3 * single.getWidth(), merged.getWidth(), 0.5);
        assertEquals(2 * single.getHeight(), merged.getHeight(), 0.5);
    }

    @Test
    void sheetLinksJumpToTheSheetsFirstPage() throws IOException {
        Pdf pdf = convert("sheets.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            link(wb, cell(s, 0, 0, "TOSECOND"), HyperlinkType.DOCUMENT, "'Second Sheet'!A1");
            link(wb, cell(s, 1, 0, "OTHERCASE"), HyperlinkType.DOCUMENT, "'SECOND SHEET'!B2");
            link(wb, cell(s, 2, 0, "TOQUOTED"), HyperlinkType.DOCUMENT, "'It''s'!A1");
            link(wb, cell(s, 3, 0, "TOHIDDEN"), HyperlinkType.DOCUMENT, "Secret!A1");
            link(wb, cell(s, 4, 0, "TONAME"), HyperlinkType.DOCUMENT, "SomeName");
            cell(wb.createSheet("Secret"), 0, 0, "HIDDEN");
            wb.setSheetHidden(1, true);
            cell(wb.createSheet("Second Sheet"), 0, 0, "SECOND");
            cell(wb.createSheet("It's"), 0, 0, "QUOTED");
        });
        assertEquals(3, pdf.pages());
        assertEquals(3, pdf.links().size(), pdf.links().toString());
        String[] words = {"TOSECOND", "OTHERCASE", "TOQUOTED"};
        int[] targets = {1, 1, 2};
        for (int i = 0; i < 3; i++) {
            Link l = pdf.over(words[i]);
            assertEquals(0, l.page());
            assertEquals(targets[i], l.target(), l.toString());
        }
    }

    @Test
    void unsafeAndHiddenLinksAreLeftOut() throws IOException {
        Pdf pdf = convert("unsafe.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            link(wb, cell(s, 0, 0, "FILELINK"), HyperlinkType.FILE, "file:///secret.txt");
            link(wb, cell(s, 1, 0, "SCRIPTLINK"), HyperlinkType.URL, "javascript:alert(1)");
            link(wb, cell(s, 2, 0, "HIDDENROW"), HyperlinkType.URL, WEB);
            s.getRow(2).setZeroHeight(true);
            link(wb, cell(s, 3, 0, "KEPT"), HyperlinkType.URL, "http://example.com/kept");
        });
        assertEquals(1, pdf.links().size(), pdf.links().toString());
        assertEquals("http://example.com/kept", pdf.over("KEPT").uri());
    }

    @Test
    void rightToLeftSheetsKeepTheLinkOnTheMirroredCell() throws IOException {
        Pdf pdf = convert("rtl.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            s.setRightToLeft(true);
            link(wb, cell(s, 0, 0, "MIRRORED"), HyperlinkType.URL, WEB);
            cell(s, 0, 2, "PLAIN");
        });
        assertEquals(1, pdf.links().size(), pdf.links().toString());
        Link l = pdf.over("MIRRORED");
        assertFalse(pdf.covers(l, "PLAIN"), l.toString());
        assertTrue(l.rect().getLowerLeftX() > pdf.words().get("PLAIN").x(), l.toString());
    }

    @Test
    void aLinkFarDownLandsOnThePageThatShowsIt() throws IOException {
        Pdf pdf = convert("deep.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            for (int r = 0; r < 250; r++) {
                cell(s, r, 0, r == 200 ? "DEEP" : "ROW" + r);
            }
            link(wb, s.getRow(200).getCell(0), HyperlinkType.URL, WEB);
        });
        assertTrue(pdf.pages() > 2, "pages " + pdf.pages());
        assertEquals(1, pdf.links().size(), pdf.links().toString());
        Link l = pdf.links().get(0);
        assertTrue(l.page() > 0 && pdf.covers(l, "DEEP"), l.toString());
        assertFalse(pdf.covers(l, "ROW199") || pdf.covers(l, "ROW201"), l.toString());
    }

    @Test
    void aRangeLinkIsRepeatedOnEachPageItCrosses() throws IOException {
        Pdf pdf = convert("range.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            for (int r = 0; r < 120; r++) {
                cell(s, r, 0, "ROW" + r);
            }
            XSSFHyperlink h = wb.getCreationHelper().createHyperlink(HyperlinkType.URL);
            h.setAddress(WEB);
            h.setFirstRow(0);
            h.setLastRow(119);
            h.setFirstColumn(0);
            h.setLastColumn(0);
            s.addHyperlink(h);
        });
        assertTrue(pdf.pages() > 1, "pages " + pdf.pages());
        for (int p = 0; p < pdf.pages(); p++) {
            assertEquals(1, pdf.on(p).size(), "page " + p + " " + pdf.links());
        }
        assertTrue(pdf.covers(pdf.on(0).get(0), "ROW0") && pdf.covers(pdf.on(0).get(0), "ROW20"),
                pdf.links().toString());
        assertTrue(pdf.covers(pdf.on(pdf.pages() - 1).get(0), "ROW119"), pdf.links().toString());
    }

    @Test
    void aCrowdedPageStopsAtTheLinkLimit() throws IOException {
        Pdf pdf = convert("crowded.xlsx", wb -> {
            XSSFSheet s = wb.createSheet("First");
            s.getPrintSetup().setScale((short) 50);
            for (int c = 0; c < 40; c++) {
                s.setColumnWidth(c, 2 * 256);
            }
            for (int r = 0; r < 70; r++) {
                for (int c = 0; c < 40; c++) {
                    link(wb, cell(s, r, c, "x"), HyperlinkType.URL, WEB);
                }
            }
        });
        assertEquals(1, pdf.pages());
        assertEquals(CellLinks.MAX_ON_PAGE, pdf.links().size());
    }

    private static XSSFCell cell(XSSFSheet s, int row, int col, String text) {
        XSSFRow r = s.getRow(row) == null ? s.createRow(row) : s.getRow(row);
        XSSFCell c = r.createCell(col);
        c.setCellValue(text);
        return c;
    }

    private static XSSFHyperlink link(XSSFWorkbook wb, XSSFCell cell, HyperlinkType type, String address) {
        XSSFHyperlink h = wb.getCreationHelper().createHyperlink(type);
        h.setAddress(address);
        cell.setHyperlink(h);
        return h;
    }

    private Pdf convert(String name, Consumer<XSSFWorkbook> build) throws IOException {
        XlsxTesting.convert(dir, name, XlsxTesting.workbook(build));
        try (PDDocument doc = Loader.loadPDF(dir.resolve(name + ".pdf").toFile())) {
            List<Link> links = new ArrayList<>();
            for (int p = 0; p < doc.getNumberOfPages(); p++) {
                for (PDAnnotation a : doc.getPage(p).getAnnotations()) {
                    if (!(a instanceof PDAnnotationLink l)) {
                        continue;
                    }
                    String uri = l.getAction() instanceof PDActionURI u ? u.getURI() : null;
                    int target = l.getDestination() instanceof PDPageDestination d
                            ? doc.getPages().indexOf(d.getPage()) : -1;
                    links.add(new Link(p, l.getRectangle(), uri, target));
                }
            }
            Map<String, Word> words = new HashMap<>();
            PDFTextStripper strip = new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<TextPosition> positions) {
                    StringBuilder sb = new StringBuilder();
                    TextPosition first = null;
                    for (int i = 0; i <= positions.size(); i++) {
                        String u = i < positions.size() ? positions.get(i).getUnicode() : " ";
                        if (!u.isBlank()) {
                            first = first == null ? positions.get(i) : first;
                            sb.append(u);
                        } else if (first != null) {
                            words.putIfAbsent(sb.toString(), new Word(getCurrentPageNo() - 1, first.getXDirAdj(),
                                    first.getPageHeight() - first.getYDirAdj()));
                            sb.setLength(0);
                            first = null;
                        }
                    }
                }
            };
            strip.setSortByPosition(true);
            strip.getText(doc);
            return new Pdf(doc.getNumberOfPages(), links, words);
        }
    }
}
