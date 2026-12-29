package stirling.software.officeconvert.topdf.rtf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Media {

    static final long MAX_TOTAL = 384L << 20;

    static final int MAX_COUNT = 20_000;

    record Item(String name, byte[] data) {}

    final List<Item> items = new ArrayList<>();

    private final Map<Key, String> names = new HashMap<>();

    private long total;

    private int drawingIds;

    boolean lost;

    String add(byte[] data, String ext) {
        // RTF writes a picture's bytes out at every use, so equal bytes share one part
        Key key = new Key(data, ext, 31 * Arrays.hashCode(data) + ext.hashCode());
        String name = names.get(key);
        if (name != null) {
            return name;
        }
        if (items.size() >= MAX_COUNT || total + data.length > MAX_TOTAL) {
            lost = true;
            return null;
        }
        name = "media/image" + (items.size() + 1) + "." + ext;
        items.add(new Item(name, data));
        names.put(key, name);
        total += data.length;
        return name;
    }

    int nextId() {
        return ++drawingIds;
    }

    long total() {
        return total;
    }

    // Comparable keeps the map quick when a file is made so that its pictures all share one hash code
    private record Key(byte[] data, String ext, int hash) implements Comparable<Key> {
        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && hash == k.hash && ext.equals(k.ext) && Arrays.equals(data, k.data);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public int compareTo(Key k) {
            int c = Arrays.compare(data, k.data);
            return c != 0 ? c : ext.compareTo(k.ext);
        }
    }
}
