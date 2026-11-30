package stirling.software.officeconvert.topdf.psd;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

class PsdPrimitivesTest {

    @Test
    void darkerAndLighterColorCompareChannelTotals() {
        float[] red = {1, 0, 0};
        float[] green = {0, 0.6f, 0};
        float[] out = new float[3];
        Blend.pixel(Blend.DARKER_COLOR, red, 0, green, 0, out);
        assertArrayEquals(green, out, "0.6 total is darker than 1");
        Blend.pixel(Blend.LIGHTER_COLOR, red, 0, green, 0, out);
        assertArrayEquals(red, out);
    }

    @Test
    void anOpenTwoKnotPathStillTakesACentredStroke() {
        int size = 100;
        ByteBuffer b = ByteBuffer.allocate(8 + 26 * 3);
        b.putInt(3).putInt(0);
        record(b, 3, new int[] {1, 0, 0, 0, 0, 0});
        knot(b, 0.5, 0.1);
        knot(b, 0.5, 0.9);
        VectorMask mask = VectorMask.of(b.array(), size, size);
        VectorMask line = mask.stroke(4, "Cntr");
        float[] row = new float[size];
        line.row(50, row);
        assertTrue(row[50] > 0.5f, "the stroke covers the line at x=50: " + row[50]);
    }

    private static void record(ByteBuffer b, int selector, int[] words) {
        b.putShort((short) selector);
        for (int w : words) {
            b.putInt(w);
        }
    }

    private static void knot(ByteBuffer b, double y, double x) {
        int fy = (int) (y * (1 << 24));
        int fx = (int) (x * (1 << 24));
        record(b, 2, new int[] {fy, fx, fy, fx, fy, fx});
    }
}
