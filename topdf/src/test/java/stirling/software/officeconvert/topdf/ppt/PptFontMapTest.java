package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.geom.Rectangle2D;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.font.FontSet;

class PptFontMapTest {

    @TempDir
    Path dir;

    @Test
    void anExplicitFontMapTargetIsKeptOverACloserWidthMatch() throws IOException {
        FontSet fonts = FontSet.builder().substitute("Calibri", "DejaVu Sans").build();
        assumeTrue(fonts.library().families().contains("DejaVu Sans")
                && fonts.library().families().contains("DejaVu Sans Condensed"));
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText("Mapped font text");
            box.setAnchor(new Rectangle2D.Double(60, 60, 500, 60));
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontFamily("Calibri");
                    r.setFontSize(20.0);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("mapped.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("mapped.pdf");
        OfficeToPdf.convert(in, pdf, OfficeToPdf.Options.defaults().fonts(fonts));
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            List<String> names = new ArrayList<>();
            fonts(d.getPage(0).getResources(), names, 0);
            assertTrue(names.stream().anyMatch(n -> n.contains("DejaVuSans")), names.toString());
            assertFalse(names.stream().anyMatch(n -> n.contains("Condensed")), names.toString());
        }
    }

    private static void fonts(PDResources res, List<String> names, int depth) throws IOException {
        if (res == null || depth > 8) {
            return;
        }
        for (COSName n : res.getFontNames()) {
            names.add(res.getFont(n).getName());
        }
        for (COSName n : res.getXObjectNames()) {
            PDXObject x = res.getXObject(n);
            if (x instanceof PDFormXObject f) {
                fonts(f.getResources(), names, depth + 1);
            }
        }
    }
}
