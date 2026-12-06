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
}
