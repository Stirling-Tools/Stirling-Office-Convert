package stirling.software.officeconvert.topdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SvgInputTest {

    @TempDir
    Path dir;

    @Test
    void svgzIsReservedForWhatItUnpacksTo() throws IOException {
        byte[] plain = elements(8 << 20);
        Path svgz = dir.resolve("big.svgz");
        Files.write(svgz, gzip(plain));
        assertTrue(Files.size(svgz) * 32 < plain.length, "compresses far better than 32 to 1");
        assertEquals(SvgInput.estimate(plain.length), SvgInput.estimate(svgz));
    }

    @Test
    void plainSvgIsReservedForItsFileSize() throws IOException {
        Path svg = dir.resolve("in.svg");
        Files.write(svg, elements(1 << 20));
        assertEquals(SvgInput.estimate(Files.size(svg)), SvgInput.estimate(svg));
    }

    @Test
    void svgzThatUnpacksPastTheLimitIsRefusedBeforeItIsParsed() throws IOException {
        Path svgz = dir.resolve("large.svgz");
        Files.write(svgz, gzip(elements((int) SvgInput.MAX_BYTES + (1 << 20))));
        assertEquals(SvgInput.estimate(SvgInput.MAX_BYTES + 1), SvgInput.estimate(svgz));
        IOException e = assertThrows(IOException.class,
                () -> OfficeToPdf.convert(svgz, dir.resolve("out.pdf"), OfficeToPdf.Options.defaults()));
        assertTrue(e.getMessage().contains("unpacks to more than"), e.getMessage());
    }

    @Test
    void damagedSvgzIsReservedForWhatUnpacksBeforeTheDamage() throws IOException {
        byte[] plain = elements(8 << 20);
        byte[] gz = gzip(plain);
        Path svgz = dir.resolve("damaged.svgz");
        Files.write(svgz, Arrays.copyOf(gz, gz.length / 2));
        assertTrue(SvgInput.estimate(svgz) > SvgInput.estimate(plain.length / 4), "counts the unpacked part");
        assertTrue(SvgInput.estimate(svgz) <= SvgInput.estimate(plain.length));
    }

    @Test
    void svgzWithManyEmptyMembersIsAnIoError() throws IOException {
        byte[] empty = gzip(new byte[0]);
        ByteArrayOutputStream members = new ByteArrayOutputStream();
        for (int i = 0; i < 500_000; i++) {
            members.write(empty);
        }
        members.write(gzip(elements(1 << 10)));
        Path svgz = dir.resolve("members.svgz");
        Files.write(svgz, members.toByteArray());
        IOException e = assertThrows(IOException.class, () -> SvgInput.estimate(svgz));
        assertTrue(e.getMessage().contains("could not be unpacked"), e.getMessage());
        assertThrows(IOException.class,
                () -> OfficeToPdf.convert(svgz, dir.resolve("out.pdf"), OfficeToPdf.Options.defaults()));
    }

    private static byte[] elements(int bytes) {
        String open = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\">";
        String close = "</svg>";
        int count = (bytes - open.length() - close.length()) / 4;
        return (open + "<g/>".repeat(Math.max(0, count)) + close).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(out)) {
            z.write(data);
        }
        return out.toByteArray();
    }
}
