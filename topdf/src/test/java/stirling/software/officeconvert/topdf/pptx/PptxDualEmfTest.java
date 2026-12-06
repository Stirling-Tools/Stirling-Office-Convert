package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.testing.Fixtures;

class PptxDualEmfTest {

    @TempDir
    Path dir;

    @Test
    void aDualMetafileWhosePlusRecordsCannotBeDrawnShowsItsPlainRecords() throws IOException {
        String pic = "<p:pic " + Decks.NS + "><p:nvPicPr><p:cNvPr id=\"7\" name=\"Picture 7\"/><p:cNvPicPr/><p:nvPr/>"
                + "</p:nvPicPr><p:blipFill><a:blip r:embed=\"rIdEmf\"/><a:stretch><a:fillRect/></a:stretch>"
                + "</p:blipFill>"
                + "<p:spPr><a:xfrm><a:off x=\"914400\" y=\"914400\"/><a:ext cx=\"1828800\" cy=\"1828800\"/></a:xfrm>"
                + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr></p:pic>";
        Fixtures.Zip z = Fixtures.edit(Decks.slideXml(pic));
        z.put("ppt/media/dual1.emf", dualEllipse());
        z.defaultType("emf", "image/x-emf");
        z.relationship("/ppt/slides/slide1.xml", "rIdEmf", Fixtures.REL + "image", "../media/dual1.emf", false);
        BufferedImage img = Decks.convert(dir, "dual.pptx", z.bytes()).render(0, 72);
        Color c = new Color(img.getRGB(144, 144));
        assertTrue(c.getRed() > 200 && c.getGreen() < 60 && c.getBlue() < 60, c.toString());
    }

    private static byte[] dualEllipse() {
        ByteBuffer header = le(28);
        header.putShort((short) 0x4001).putShort((short) 1).putInt(28).putInt(16);
        header.putInt(0xDBC01002).putInt(0).putInt(96).putInt(96);
        ByteBuffer plus = le(36 + 32);
        plus.putShort((short) 0x400A).putShort((short) 0x8000).putInt(36).putInt(24);
        plus.putInt(0xFF0000FF).putInt(1).putFloat(0).putFloat(0).putFloat(8).putFloat(8);
        plus.putShort((short) 0x400E).putShort((short) 0x8000).putInt(32).putInt(20);
        plus.putInt(0xFFFF0000).putFloat(10).putFloat(10).putFloat(80).putFloat(80);
        ByteBuffer end = le(12);
        end.putShort((short) 0x4002).putShort((short) 0).putInt(12).putInt(0);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(comment(header.array()));
        body.writeBytes(comment(plus.array()));
        body.writeBytes(le(24).putInt(39).putInt(24).putInt(1).putInt(0).putInt(0x0000FF).putInt(0).array());
        body.writeBytes(le(12).putInt(37).putInt(12).putInt(1).array());
        body.writeBytes(le(24).putInt(42).putInt(24).putInt(10).putInt(10).putInt(90).putInt(90).array());
        body.writeBytes(comment(end.array()));
        body.writeBytes(le(20).putInt(14).putInt(20).putInt(0).putInt(16).putInt(20).array());
        byte[] records = body.toByteArray();
        int total = 88 + records.length;
        ByteBuffer b = le(total);
        b.putInt(1).putInt(88);
        b.putInt(0).putInt(0).putInt(99).putInt(99);
        b.putInt(0).putInt(0).putInt(2646).putInt(2646);
        b.putInt(0x464D4520).putInt(0x10000).putInt(total).putInt(8).putShort((short) 2).putShort((short) 0);
        b.putInt(0).putInt(0).putInt(0).putInt(1024).putInt(768).putInt(320).putInt(240);
        b.put(records);
        return b.array();
    }

    private static byte[] comment(byte[] plus) {
        return le(16 + plus.length).putInt(70).putInt(16 + plus.length).putInt(4 + plus.length).putInt(0x2B464D45)
                .put(plus).array();
    }

    private static ByteBuffer le(int n) {
        return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
    }
}
