package stirling.software.officeconvert.topdf.html;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.XmlDeclaration;

import stirling.software.officeconvert.topdf.mail.MailCharsets;

/** Parses a page in the encoding a browser reads it in, where that is not the one the parser picks by itself. */
final class HtmlEncoding {

    // The labels browsers know and Java does not; what else MailCharsets reads is found in mail only
    private static final Set<String> BROWSER_ONLY = Set.of("x-unicode20utf8", "iso-8859-6-e", "iso-8859-6-i",
            "iso-8859-8-e", "iso-8859-8-i", "visual", "logical", "koi8-ru", "chinese", "csgb2312", "gb_2312-80", "x-gbk",
            "cn-big5", "x-x-big5", "csksc56011987", "iso-ir-149", "korean", "ks_c_5601-1989", "x-user-defined", "ucs-2");

    private HtmlEncoding() {}

    static Document parse(byte[] bytes) throws IOException {
        Document doc = Jsoup.parse(new ByteArrayInputStream(bytes), null, "");
        Charset browser = marked(bytes) ? null : browser(bytes, doc);
        if (browser == null) {
            return doc;
        }
        // lets the first tree go before the second is built
        doc = null;
        return Jsoup.parse(new ByteArrayInputStream(bytes), browser.name(), "");
    }

    /** The encoding a browser takes where it is not the one {@code doc} was read in; null where it is. */
    static Charset browser(byte[] bytes, Document doc) {
        Charset found = doc.charset();
        if (!asciiBased(found)) {
            // the label was read as ASCII bytes, so UTF-16 cannot be true: a browser takes UTF-8
            return mostlyUtf8(bytes) ? StandardCharsets.UTF_8 : MailCharsets.WESTERN;
        }
        Charset named = named(doc);
        if (!found.equals(StandardCharsets.UTF_8)) {
            // a legacy label means its Windows superset: iso-8859-1 is Windows-1252, gb2312 is GB18030
            Charset wider = named != null && asciiBased(named) ? named : MailCharsets.forName(found.name());
            return wider == null || wider.equals(found) ? null : wider;
        }
        // a label only browsers know, or one further down, is believed over the bytes, Windows-1252 apart
        if (named != null && asciiBased(named) && !named.equals(found) && !named.equals(MailCharsets.WESTERN)) {
            return named;
        }
        if (mostlyUtf8(bytes)) {
            return null;
        }
        // not UTF-8: the page names no encoding, or one the parser does not know or did not reach
        if (StandardCharsets.UTF_8.equals(named)) {
            return null;
        }
        return named == null || !asciiBased(named) ? MailCharsets.WESTERN : named;
    }

    // The first label that names a known encoding: a browser passes over the others, and asks the XML line last
    private static Charset named(Document doc) {
        for (Element meta : doc.select("meta[charset], meta[http-equiv=content-type]")) {
            String label = meta.hasAttr("charset") ? meta.attr("charset")
                    : MailCharsets.metaCharset(meta.attr("content").getBytes(StandardCharsets.ISO_8859_1));
            Charset known = known(label);
            if (known != null) {
                return known;
            }
        }
        XmlDeclaration xml = doc.childNodeSize() > 0 && doc.childNode(0) instanceof Comment c && c.isXmlDeclaration()
                ? c.asXmlDeclaration() : null;
        String label = xml == null || !xml.name().equalsIgnoreCase("xml") ? "" : xml.attr("encoding");
        return known(label);
    }

    private static Charset known(String label) {
        if (label == null) {
            return null;
        }
        String name = label.strip().toLowerCase(Locale.ROOT);
        return BROWSER_ONLY.contains(name) || javaKnows(name) ? MailCharsets.forName(name) : null;
    }

    private static boolean javaKnows(String name) {
        try {
            return Charset.isSupported(name);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean marked(byte[] b) {
        int n = b.length;
        return n >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF
                || n >= 2 && ((b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF
                        || (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE)
                || n >= 4 && b[0] == 0 && b[1] == 0 && (b[2] & 0xFF) == 0xFE && (b[3] & 0xFF) == 0xFF;
    }

    private static boolean asciiBased(Charset c) {
        try {
            return "<".equals(new String(new byte[] {'<'}, c));
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Overlong forms, surrogates and what lies past U+10FFFF show in the second byte
    private static boolean second(int lead, int b) {
        return switch (lead) {
            case 0xE0 -> b >= 0xA0;
            case 0xED -> b < 0xA0;
            case 0xF0 -> b >= 0x90;
            case 0xF4 -> b < 0x90;
            default -> true;
        };
    }

    /** False when bytes that are not UTF-8 outnumber the characters that are: one damaged byte leaves a page UTF-8. */
    static boolean mostlyUtf8(byte[] b) {
        int sound = 0;
        int broken = 0;
        for (int i = 0; i < b.length; ) {
            int lead = b[i] & 0xFF;
            if (lead < 0x80) {
                i++;
                continue;
            }
            int tail = lead >= 0xC2 && lead <= 0xDF ? 1 : lead >= 0xE0 && lead <= 0xEF ? 2
                    : lead >= 0xF0 && lead <= 0xF4 ? 3 : -1;
            int n = 0;
            while (n < tail && i + 1 + n < b.length && (b[i + 1 + n] & 0xC0) == 0x80
                    && (n > 0 || second(lead, b[i + 1] & 0xFF))) {
                n++;
            }
            if (n == tail) {
                sound++;
                i += 1 + tail;
            } else {
                broken++;
                i++;
            }
        }
        return broken <= sound;
    }
}
