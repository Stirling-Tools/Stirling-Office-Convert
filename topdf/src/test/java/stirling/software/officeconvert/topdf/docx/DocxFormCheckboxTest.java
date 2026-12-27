package stirling.software.officeconvert.topdf.docx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocxFormCheckboxTest {

    @TempDir
    Path dir;

    private static String box(String state) {
        return "<w:r><w:fldChar w:fldCharType=\"begin\"><w:ffData><w:name w:val=\"\"/><w:enabled/><w:checkBox>"
                + "<w:sizeAuto/>" + state + "</w:checkBox></w:ffData></w:fldChar></w:r><w:r><w:instrText>"
                + " FORMCHECKBOX </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
    }

    @Test
    void legacyCheckBoxesShowTheirState() throws IOException {
        String body = "<w:p>" + box("<w:default w:val=\"1\"/>") + "<w:r><w:t xml:space=\"preserve\"> yes</w:t></w:r></w:p>"
                + "<w:p>" + box("<w:default w:val=\"1\"/><w:checked w:val=\"0\"/>")
                + "<w:r><w:t xml:space=\"preserve\"> no</w:t></w:r></w:p>";
        String text = DocxDoc.render(dir, "checkbox", new DocxDoc().body(body).bytes()).text();
        assertTrue(text.contains("☒ yes") && text.contains("☐ no"), text);
    }

    @Test
    void anExactSizeCheckBoxIsDrawnAtItsOwnSize() throws IOException {
        String big = box("<w:default w:val=\"1\"/>").replace("<w:sizeAuto/>", "<w:size w:val=\"80\"/>");
        String body = "<w:p>" + big + "<w:r><w:t xml:space=\"preserve\"> Big</w:t></w:r></w:p><w:p>"
                + box("<w:default w:val=\"1\"/>") + "<w:r><w:t xml:space=\"preserve\"> Auto</w:t></w:r></w:p>";
        DocxDoc.Rendered r = DocxDoc.render(dir, "checkboxsize", new DocxDoc().body(body).bytes());
        float bigX = r.word("Big").x();
        float autoX = r.word("Auto").x();
        assertTrue(bigX > autoX + 15, bigX + " " + autoX);
    }

    @Test
    void aCheckBoxResultHoldingOnlyABookmarkStillShowsTheBox() throws IOException {
        String box = "<w:r><w:fldChar w:fldCharType=\"begin\"><w:ffData><w:checkBox><w:sizeAuto/><w:default w:val=\"1\"/>"
                + "</w:checkBox></w:ffData></w:fldChar></w:r><w:r><w:instrText> FORMCHECKBOX </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:fldSimple w:instr=\" SET x 1 \">"
                + "<w:bookmarkStart w:id=\"1\" w:name=\"x\"/><w:r><w:t>hidden</w:t></w:r></w:fldSimple>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        String body = "<w:p>" + box + "<w:r><w:t xml:space=\"preserve\"> yes</w:t></w:r></w:p>";
        String text = DocxDoc.render(dir, "checkboxmark", new DocxDoc().body(body).bytes()).text();
        assertTrue(text.contains("☒ yes") && !text.contains("hidden"), text);
    }

    @Test
    void aHiddenSetInsideAPageFieldLeavesThePageNumberAlone() throws IOException {
        String page = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:fldSimple w:instr=\" SET x 1 \"><w:r><w:rPr>"
                + "<w:vanish/></w:rPr><w:t>gone</w:t></w:r></w:fldSimple><w:r><w:t>9</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
        String body = "<w:p><w:r><w:t xml:space=\"preserve\">Page </w:t></w:r>" + page + "</w:p>";
        String text = DocxDoc.render(dir, "pageset", new DocxDoc().body(body).bytes()).text();
        assertTrue(text.contains("Page 1"), text);
    }
}
