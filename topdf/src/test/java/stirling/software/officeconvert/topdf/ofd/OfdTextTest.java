package stirling.software.officeconvert.topdf.ofd;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class OfdTextTest {

    @Test
    void textCodeEscapesDecodeToSingleCharacters() {
        assertEquals("A B", OfdText.unescape("A\\0020B"));
        assertEquals("\u4e2d", OfdText.unescape("\\4E2D"));
    }

    @Test
    void textWithoutFullEscapesStaysUnchanged() {
        assertEquals("plain", OfdText.unescape("plain"));
        assertEquals("C:\\dir", OfdText.unescape("C:\\dir"));
        assertEquals("end\\12", OfdText.unescape("end\\12"));
    }
}
