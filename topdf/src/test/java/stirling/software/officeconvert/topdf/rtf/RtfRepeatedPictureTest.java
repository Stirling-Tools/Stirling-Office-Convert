package stirling.software.officeconvert.topdf.rtf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.testing.Fixtures;

class RtfRepeatedPictureTest {

    @TempDir
    Path dir;

    private static String pict(byte[] png, int twips, String extra) {
        return "{\\pict\\pngblip\\picwgoal" + twips + "\\pichgoal" + twips + extra + " "
                + HexFormat.of().formatHex(png) + "}";
    }

    private static int count(String text, String what) {
        return text.split(what, -1).length - 1;
    }

    @Test
    void equalBytesAreStoredOnce() {
        Media media = new Media();
        byte[] red = Fixtures.png(4, 2, Color.RED);
        assertEquals("media/image1.png", media.add(red, "png"));
        assertEquals("media/image1.png", media.add(red.clone(), "png"), "a repeat gets the part of the first copy");
        assertEquals(1, media.items.size());
        assertEquals(red.length, media.total(), "a repeat is not charged again");
        assertEquals("media/image2.png", media.add(Fixtures.png(4, 2, Color.BLUE), "png"));
        assertEquals("media/image3.bmp", media.add(red.clone(), "bmp"), "another type is another part");
        assertEquals("media/image1.png", media.add(red.clone(), "png"));
        assertEquals(3, media.items.size());
    }

    @Test
    void aRepeatStillFitsWhenTheLimitIsReached() {
        Media media = new Media();
        for (int i = 0; i < Media.MAX_COUNT; i++) {
            assertNotNull(media.add(ByteBuffer.allocate(4).putInt(i).array(), "png"));
        }
        assertEquals("media/image8.png", media.add(ByteBuffer.allocate(4).putInt(7).array(), "png"));
        assertFalse(media.lost);
        assertNull(media.add(ByteBuffer.allocate(4).putInt(-1).array(), "png"));
        assertTrue(media.lost);
    }

    @Test
    void differentPicturesWithOneHashCodeStayApart() {
        Media media = new Media();
        int n = 1 << 12;
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < n; i++) {
                // the byte pairs (1, 0) and (0, 31) add the same to Arrays.hashCode
                byte[] data = new byte[24];
                for (int bit = 0; bit < 12; bit++) {
                    boolean set = (i >> bit & 1) != 0;
                    data[bit * 2] = (byte) (set ? 1 : 0);
                    data[bit * 2 + 1] = (byte) (set ? 0 : 31);
                }
                assertEquals("media/image" + (i + 1) + ".png", media.add(data, "png"));
            }
        }
        assertEquals(n, media.items.size());
    }

    @Test
    void repeatedPicturesShareOnePartAndKeepTheirOwnSizeAndCrop() throws IOException {
        byte[] red = Fixtures.png(4, 2, Color.RED);
        byte[] blue = Fixtures.png(4, 2, Color.BLUE);
        RtfPackageTest.Pkg p = RtfPackageTest.convert(RtfPackageTest.HEAD + "{\\header\\pard " + pict(red, 720, "")
                + "\\par}\\pard " + pict(red, 1440, "") + pict(blue, 1440, "") + pict(red, 2880, "\\piccropl720")
                + "{\\shp{\\*\\shpinst\\shpleft0\\shptop0\\shpright1440\\shpbottom1440{\\sp{\\sn shapeType}{\\sv 75}}"
                + "{\\sp{\\sn pib}{\\sv " + pict(red, 1440, "") + "}}}}\\par}");
        List<String> media = p.parts().keySet().stream().filter(n -> n.startsWith("word/media/")).sorted().toList();
        assertEquals(List.of("word/media/image1.png", "word/media/image2.png"), media);
        assertArrayEquals(red, p.parts().get("word/media/image1.png"));
        assertArrayEquals(blue, p.parts().get("word/media/image2.png"));
        assertFalse(p.outcome().lost(), p.outcome().toString());
        String b = p.body();
        assertEquals(4, count(b, "<w:drawing>"), b);
        String rels = p.part("word/_rels/document.xml.rels");
        assertEquals(1, count(rels, "Target=\"media/image1.png\""), rels);
        assertEquals(1, count(rels, "Target=\"media/image2.png\""), rels);
        String header = p.parts().keySet().stream().filter(n -> n.matches("word/_rels/header\\d+\\.xml\\.rels"))
                .findFirst().orElseThrow();
        assertEquals(1, count(p.part(header), "Target=\"media/image1.png\""), p.part(header));
        assertTrue(b.contains("<wp:extent cx=\"914400\" cy=\"914400\"/>"), b);
        assertTrue(b.contains("<wp:extent cx=\"1371600\" cy=\"1828800\"/>") && b.contains("<a:srcRect l=\"25000\""), b);
    }

    @Test
    void thePdfHoldsARepeatedPictureOnce() throws IOException {
        byte[] red = Fixtures.png(40, 20, Color.RED);
        byte[] blue = Fixtures.png(40, 20, Color.BLUE);
        String rtf = "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}}\\pard One " + pict(red, 1440, "") + "\\par\\page "
                + "\\pard Two " + pict(red, 2880, "") + "\\par\\page \\pard Three " + pict(blue, 1440, "") + "\\par}";
        Path in = Files.write(dir.resolve("logo.rtf"), rtf.getBytes(StandardCharsets.ISO_8859_1));
        Path out = dir.resolve("logo.pdf");
        OfficeToPdf.convert(in, out, OfficeToPdf.Options.defaults().timeout(Duration.ofMinutes(2)));
        try (PDDocument doc = Loader.loadPDF(out.toFile())) {
            assertEquals(3, doc.getNumberOfPages());
            List<COSBase> images = new ArrayList<>();
            for (PDPage page : doc.getPages()) {
                PDResources res = page.getResources();
                for (COSName name : res.getXObjectNames()) {
                    if (res.isImageXObject(name)) {
                        images.add(res.getXObject(name).getCOSObject());
                    }
                }
            }
            assertEquals(3, images.size(), "every page still draws its picture");
            assertSame(images.get(0), images.get(1), "both copies draw one stored image");
            assertNotSame(images.get(0), images.get(2), "a different picture is a different image");
        }
    }
}
