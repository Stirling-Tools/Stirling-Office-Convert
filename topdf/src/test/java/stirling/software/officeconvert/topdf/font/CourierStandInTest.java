package stirling.software.officeconvert.topdf.font;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.testing.TestFonts;

class CourierStandInTest {

    @TempDir
    Path dir;

    @Test
    void courierTakesACourierDesignAndOtherMonospaceFontsTheSansOne() throws IOException {
        Files.write(dir.resolve("LiberationMono.ttf"), TestFonts.renamed("Liberation Mono"));
        Files.write(dir.resolve("FreeMono.ttf"), TestFonts.renamed("FreeMono"));
        FontLibrary fonts = FontLibrary.of(List.of(dir));
        assertEquals("FreeMono", fonts.find("Courier New", false, false).family());
        assertEquals("FreeMono", fonts.find("Courier", false, false).family());
        assertEquals("Liberation Mono", fonts.find("Menlo", false, false).family());
    }

    @Test
    void courierKeepsTheLineHeightOfCourierNew() throws IOException {
        Files.write(dir.resolve("FreeMono.ttf"), TestFonts.renamed("FreeMono"));
        FontLibrary fonts = FontLibrary.of(List.of(dir));
        float[] courierNew = fonts.find("Courier New", false, false).officeLine();
        float[] courier = fonts.find("Courier", false, false).officeLine();
        assertNotNull(courier);
        assertArrayEquals(courierNew, courier);
    }
}
