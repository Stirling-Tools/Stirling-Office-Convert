package stirling.software.officeconvert.topdf.doc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import org.apache.poi.hwpf.model.FFData;
import org.apache.poi.util.LittleEndian;

import stirling.software.officeconvert.topdf.field.StoredFields;

final class Fields {

    static final int MAX_DEPTH = 32;

    static final int MAX_CODE = 2048;

    static final class Frame {

        final StringBuilder code = new StringBuilder();

        boolean separated;

        String url;

        String anchor;

        String complex;

        boolean open;

        String name;
        int formData = -1;

        boolean shown;
    }

    private final Deque<Frame> stack = new ArrayDeque<>();

    private int overflow;

    void begin(int formData) {
        if (stack.size() >= MAX_DEPTH) {
            overflow++;
            return;
        }
        Frame f = new Frame();
        f.formData = formData;
        stack.push(f);
    }

    Frame separate() {
        if (overflow > 0 || stack.isEmpty()) {
            return null;
        }
        Frame f = stack.peek();
        if (f.separated) {
            return null;
        }
        f.separated = true;
        interpret(f);
        return f;
    }

    Frame end() {
        if (overflow > 0) {
            overflow--;
            return null;
        }
        return stack.isEmpty() ? null : stack.pop();
    }

    boolean visible() {
        if (overflow > 0) {
            return false;
        }
        for (Frame f : stack) {
            if (!f.separated) {
                return false;
            }
        }
        return true;
    }

    void code(char c) {
        for (Frame f : stack) {
            if (!f.separated) {
                if (f.code.length() < MAX_CODE) {
                    f.code.append(c);
                }
                return;
            }
        }
    }

    void picture(int fc) {
        for (Frame f : stack) {
            if (!f.separated) {
                f.formData = fc;
                return;
            }
        }
    }

    void shown() {
        for (Frame f : stack) {
            f.shown = true;
        }
    }

    boolean inTocResult() {
        for (Frame f : stack) {
            if (f.separated && "TOC".equals(f.name)) {
                return true;
            }
        }
        return false;
    }

    Frame link() {
        for (Frame f : stack) {
            if (f.url != null || f.anchor != null) {
                return f;
            }
        }
        return null;
    }

    List<Frame> openComplex() {
        List<Frame> out = new ArrayList<>();
        for (Frame f : stack) {
            if (f.open) {
                out.add(f);
            }
        }
        return out;
    }

    static String checkBox(Frame f, byte[] data) {
        int at = formData(f, data, "FORMCHECKBOX");
        if (at < 0) {
            return null;
        }
        int bits = LittleEndian.getUShort(data, at + 4);
        if ((bits & 3) != 1) {
            return null;
        }
        int state = (bits >> 2) & 0x1F;
        if (state == 25) {
            try {
                state = new FFData(data, at).getDefaultDropDownItemIndex();
            } catch (RuntimeException e) {
                return null;
            }
        }
        return state == 1 ? "\u2612" : "\u2610";
    }

    static int checkBoxSize(Frame f, byte[] data) {
        int at = formData(f, data, "FORMCHECKBOX");
        if (at < 0 || (LittleEndian.getUShort(data, at + 4) & 0x400) == 0) {
            return 0;
        }
        int hps = LittleEndian.getUShort(data, at + 8);
        return hps >= 2 && hps <= 3276 ? hps : 0;
    }

    static String dropDownChoice(Frame f, byte[] data) {
        int at = formData(f, data, "FORMDROPDOWN");
        if (at < 0) {
            return null;
        }
        int bits = LittleEndian.getUShort(data, at + 4);
        if ((bits & 3) != 2) {
            return null;
        }
        try {
            FFData ff = new FFData(data, at);
            String[] list = ff.getDropList();
            int i = (bits >> 2) & 0x1F;
            if (list == null) {
                return null;
            }
            if (i >= list.length) {
                i = ff.getDefaultDropDownItemIndex();
            }
            return i >= 0 && i < list.length ? list[i] : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int formData(Frame f, byte[] data, String type) {
        List<String> t = tokens(f.code.toString());
        int at = f.formData;
        if (t.isEmpty() || !t.get(0).equalsIgnoreCase(type) || data == null || at < 0
                || at > data.length - 14) {
            return -1;
        }
        if (LittleEndian.getInt(data, at) != -1) {
            at += LittleEndian.getUShort(data, at + 4);
        }
        if (at > data.length - 10 || LittleEndian.getInt(data, at) != -1) {
            return -1;
        }
        return at;
    }

    static boolean drawnWithoutResult(Frame f) {
        List<String> t = tokens(f.code.toString());
        if (t.isEmpty()) {
            return false;
        }
        String name = t.get(0).toUpperCase(Locale.ROOT);
        return StoredFields.stored(name) || name.equals("EQ");
    }

    static void interpret(Frame f) {
        List<String> t = tokens(f.code.toString());
        if (t.isEmpty()) {
            return;
        }
        String name = t.get(0).toUpperCase(Locale.ROOT);
        f.name = name;
        switch (name) {
            case "PAGE", "NUMPAGES", "SECTIONPAGES" -> f.complex = String.join(" ", t);
            case "EQ" -> f.complex = f.code.toString().strip();
            case "HYPERLINK" -> hyperlink(f, t);
            default -> {
            }
        }
    }

    private static void hyperlink(Frame f, List<String> t) {
        String target = null;
        for (int i = 1; i < t.size(); i++) {
            String s = t.get(i);
            if (s.startsWith("\\") && s.length() > 1) {
                char sw = Character.toLowerCase(s.charAt(1));
                if ((sw == 'l' || sw == 'o' || sw == 't') && i + 1 < t.size()) {
                    if (sw == 'l') {
                        f.anchor = t.get(i + 1);
                    }
                    i++;
                }
            } else if (target == null) {
                target = s;
            }
        }
        if (target != null && safe(target)) {
            f.url = target.strip();
        }
        if (f.anchor != null && f.anchor.isBlank()) {
            f.anchor = null;
        }
    }

    static boolean safe(String url) {
        String u = url.strip().toLowerCase(Locale.ROOT);
        return (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("mailto:")) && u.length() < 2048;
    }

    static List<String> tokens(String code) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        boolean any = false;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '"') {
                if (quoted) {
                    out.add(cur.toString());
                    cur.setLength(0);
                    any = false;
                }
                quoted = !quoted;
            } else if (!quoted && Character.isWhitespace(c)) {
                if (any) {
                    out.add(cur.toString());
                    cur.setLength(0);
                    any = false;
                }
            } else {
                cur.append(c);
                any = true;
            }
        }
        if (any || quoted && !cur.isEmpty()) {
            out.add(cur.toString());
        }
        return out;
    }
}
