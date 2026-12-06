package stirling.software.officeconvert.topdf.doc;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import org.junit.jupiter.api.Test;

class DocFormCheckboxTest {

    private static byte[] formData(boolean checked) {
        ByteBuffer b = ByteBuffer.allocate(120).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(120).putShort((short) 0x44).position(0x44);
        b.putInt(-1).putShort((short) (1 | (checked ? 1 : 0) << 2)).putShort((short) 0).putShort((short) 0);
        b.putShort((short) 0).putShort((short) 0);
        b.putShort((short) 0);
        for (int i = 0; i < 5; i++) {
            b.putShort((short) 0).putShort((short) 0);
        }
        return b.array();
    }

    @Test
    void aLegacyCheckBoxShowsItsState() throws IOException {
        byte[] doc = new WordFixture().data(formData(true)).para(List.of(WordFixture.run("Agree "),
                WordFixture.run("\u0013", Sprms.special(), Sprms.u32(0x6A03, 0)), WordFixture.run(" FORMCHECKBOX "),
                WordFixture.run("\u0015", Sprms.special()), WordFixture.run(" end")), 0).build();
        String xml = DocTest.body(doc);
        assertTrue(xml.contains("☒"), xml);
    }
}
