package stirling.software.officeconvert.topdf.doc;

import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void anUndefinedCheckBoxIsUncheckedWhateverItsDefault() throws IOException {
        ByteBuffer data = ByteBuffer.wrap(formData(false)).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort(0x48, (short) (1 | 25 << 2)).putShort(0x52, (short) 1);
        byte[] doc = new WordFixture().data(data.array()).para(List.of(WordFixture.run("Agree "),
                WordFixture.run("\u0013", Sprms.special(), Sprms.u32(0x6A03, 0)), WordFixture.run(" FORMCHECKBOX "),
                WordFixture.run("\u0015", Sprms.special()), WordFixture.run(" end")), 0).build();
        String xml = DocTest.body(doc);
        assertTrue(xml.contains("☐") && !xml.contains("☒"), xml);
    }

    @Test
    void aFixedSizeCheckBoxTakesItsOwnSize() throws IOException {
        ByteBuffer data = ByteBuffer.wrap(formData(true)).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort(0x48, (short) (data.getShort(0x48) | 0x400)).putShort(0x4C, (short) 40);
        byte[] doc = new WordFixture().data(data.array()).para(List.of(WordFixture.run("Agree "),
                WordFixture.run("\u0013", Sprms.special(), Sprms.u32(0x6A03, 0)), WordFixture.run(" FORMCHECKBOX "),
                WordFixture.run("\u0015", Sprms.special(), Sprms.size(20)), WordFixture.run(" end")), 0).build();
        String xml = DocTest.body(doc);
        String run = xml.substring(xml.lastIndexOf("<w:r>", xml.indexOf("☒")), xml.indexOf("☒"));
        assertTrue(run.contains("<w:sz w:val=\"40\"/>") && !run.contains("<w:sz w:val=\"20\"/>"), run);
    }

    @Test
    void theFormDataPointerOnThePictureCharacterIsUsed() throws IOException {
        byte[] data = new byte[240];
        System.arraycopy(formData(false), 0, data, 0, 120);
        System.arraycopy(formData(true), 0, data, 120, 120);
        byte[] doc = new WordFixture().data(data).para(List.of(WordFixture.run("Agree "),
                WordFixture.run("\u0013", Sprms.special()), WordFixture.run(" FORMCHECKBOX "),
                WordFixture.run("\u0001", Sprms.special(), Sprms.u32(0x6A03, 120)),
                WordFixture.run("\u0015", Sprms.special()), WordFixture.run(" end")), 0).build();
        String xml = DocTest.body(doc);
        assertTrue(xml.contains("☒") && !xml.contains("☐"), xml);
    }

    @Test
    void aSeparatedCheckBoxWithAnEmptyResultShowsItsState() throws IOException {
        byte[] doc = new WordFixture().data(formData(true)).para(List.of(WordFixture.run("Agree "),
                WordFixture.run("\u0013", Sprms.special(), Sprms.u32(0x6A03, 0)), WordFixture.run(" FORMCHECKBOX "),
                WordFixture.run("\u0014", Sprms.special()), WordFixture.run("\u0005"),
                WordFixture.run("\u0015", Sprms.special()),
                WordFixture.run(" end")), 0).build();
        String xml = DocTest.body(doc);
        assertTrue(xml.contains("☒"), xml);
    }

    @Test
    void aDeletedCheckBoxShowsNothing() throws IOException {
        byte[] del = Sprms.u8(0x0800, 1);
        byte[] doc = new WordFixture().data(formData(true)).para(List.of(WordFixture.run("Agree "),
                WordFixture.run("\u0013", Sprms.special(), Sprms.u32(0x6A03, 0), del),
                WordFixture.run(" FORMCHECKBOX ", del), WordFixture.run("\u0015", Sprms.special(), del),
                WordFixture.run(" end")), 0).build();
        String xml = DocTest.body(doc);
        assertFalse(xml.contains("☒") || xml.contains("☐"), xml);
    }
}
