package stirling.software.officeconvert.extract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;

class FoundryFontNameTest {

    private static FontInfo resolve(String name) throws IOException {
        COSDictionary dict = new COSDictionary();
        dict.setItem(COSName.TYPE, COSName.FONT);
        dict.setItem(COSName.SUBTYPE, COSName.TYPE1);
        dict.setName(COSName.BASE_FONT, name);
        return new FontResolver().resolve(new PDType1Font(dict));
    }

    @Test
    void aMonotypeScriptFaceIsNotSwappedForCourier() throws IOException {
        FontInfo corsiva = resolve("ABCDEF+MonotypeCorsiva");
        assertFalse(corsiva.mono());
        assertNotEquals("Courier New", corsiva.family());
    }

    @Test
    void aUnicodeFaceKeepsItsProportionalPitch() throws IOException {
        FontInfo arial = resolve("ArialUnicodeMS");
        assertEquals("Arial Unicode MS", arial.family());
        assertFalse(arial.mono());
        assertFalse(resolve("LucidaSansUnicode").mono());
    }

    @Test
    void namedMonospaceFacesStayMonospace() throws IOException {
        assertTrue(resolve("LucidaConsole").mono());
        FontInfo dejavu = resolve("DejaVuSansMono");
        assertTrue(dejavu.mono());
        assertEquals("Courier New", dejavu.family());
    }
}
