package stirling.software.officeconvert.topdf.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.apache.poi.hslf.blip.WMF;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.junit.jupiter.api.Test;

class LegacyOfficePicturesTest {

    private static byte[] wmf() {
        ByteBuffer b = ByteBuffer.allocate(22 + 18 + 6 + 4000).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x9AC6CDD7).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 100)
                .putShort((short) 100).putShort((short) 1440).putInt(0);
        short sum = 0;
        for (int i = 0; i < 20; i += 2) {
            sum ^= b.getShort(i);
        }
        b.putShort(sum);
        int words = (18 + 6 + 4000) / 2;
        b.putShort((short) 1).putShort((short) 9).putShort((short) 0x300).putInt(words).putShort((short) 0)
                .putInt(3).putShort((short) 0);
        for (int i = 0; i < 1000; i++) {
            b.putInt(i * 2654435761L > 0 ? (int) (i * 2654435761L) : i);
        }
        b.putInt(3).putShort((short) 0);
        return b.array();
    }

    @Test
    void aMetafileStoredWithTwoIdsIsKept() throws Exception {
        try (HSLFSlideShow ppt = new HSLFSlideShow()) {
            WMF picture = (WMF) ppt.addPicture(wmf(), PictureType.WMF);
            picture.setSignature(0x2170);
            picture.setData(wmf());
            byte[] before = picture.getRawData().clone();
            assertTrue(LegacyOffice.boundPicture(picture, 32 << 20));
            assertArrayEquals(before, picture.getRawData());
        }
    }
}
