package stirling.software.officeconvert.topdf.docx;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import stirling.software.officeconvert.topdf.io.Dom;
import stirling.software.officeconvert.topdf.io.OfficeZip;
import stirling.software.officeconvert.topdf.io.Relationship;

final class DataBindings {

    private static final String CORE = "{6C3C8BC8-F283-45AE-878A-BAB7291924A1}";

    private static final String APP = "{6668398D-A668-4E3E-A5EB-62B293D839F1}";

    private static final Pattern PREFIX = Pattern.compile("xmlns:([\\w.-]+)\\s*=\\s*['\"]([^'\"]*)['\"]");

    private static final Pattern STEP = Pattern.compile("(?:([\\w.-]+):)?([\\w.-]+)(?:\\[0*(\\d{1,9})])?");

    private static final int MAX_STORES = 64;

    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

    private final OfficeZip zip;

    private Map<String, Document> stores;

    private Map<String, String> placeholders;

    DataBindings(OfficeZip zip) {
        this.zip = zip;
    }

    String value(XEl binding) throws InterruptedIOException {
        String id = binding.attr("storeItemID");
        String xpath = binding.attr("xpath");
        if (id == null || xpath == null || zip == null || xpath.contains("//")) {
            return null;
        }
        Document store = store(id.strip().toUpperCase(Locale.ROOT));
        if (store == null) {
            return null;
        }
        Map<String, String> prefixes = new HashMap<>();
        Matcher m = PREFIX.matcher(binding.attr("prefixMappings", ""));
        while (m.find()) {
            prefixes.put(m.group(1), m.group(2));
        }
        Node node = store;
        for (String step : xpath.strip().split("/")) {
            if (step.isEmpty()) {
                continue;
            }
            Matcher s = STEP.matcher(step.strip());
            if (!s.matches()) {
                return null;
            }
            String ns = s.group(1) == null ? null : prefixes.get(s.group(1));
            if (s.group(1) != null && ns == null) {
                return null;
            }
            int wanted = s.group(3) == null ? 1 : Integer.parseInt(s.group(3));
            Node found = null;
            for (Node c = node.getFirstChild(); c != null && found == null; c = c.getNextSibling()) {
                if (c instanceof Element e && s.group(2).equals(e.getLocalName())
                        && (ns == null ? e.getNamespaceURI() == null : ns.equals(e.getNamespaceURI()))
                        && --wanted == 0) {
                    found = c;
                }
            }
            if (found == null) {
                return null;
            }
            node = found;
        }
        return node == store ? null : node.getTextContent();
    }

    private Document store(String id) throws InterruptedIOException {
        if (stores == null) {
            stores = new HashMap<>();
            put(CORE, "core-properties");
            put(APP, "extended-properties");
            List<String> parts;
            try {
                parts = List.copyOf(zip.partNames());
            } catch (RuntimeException e) {
                parts = List.of();
            }
            int tried = 0;
            for (String part : parts) {
                if (stores.size() >= MAX_STORES || tried >= 4 * MAX_STORES) {
                    break;
                }
                if (part.matches("/?customXml/item\\d+\\.xml")) {
                    tried++;
                    try {
                        customItem(part);
                    } catch (InterruptedIOException e) {
                        throw e;
                    } catch (IOException | RuntimeException e) {
                        continue;
                    }
                }
            }
        }
        return stores.get(id);
    }

    private void customItem(String part) throws IOException {
        Relationship props = zip.relationships(part).first("customXmlProps");
        String item = props == null || props.part() == null || !zip.exists(props.part()) ? null
                : zip.xml(props.part()).getDocumentElement().getAttributeNS(
                        "http://schemas.openxmlformats.org/officeDocument/2006/customXml", "itemID");
        if (item != null && !item.isEmpty()) {
            stores.putIfAbsent(item.strip().toUpperCase(Locale.ROOT), zip.xml(part));
        }
    }

    String placeholder(String docPart) throws InterruptedIOException {
        if (placeholders == null) {
            placeholders = new HashMap<>();
            try {
                Relationship g = zip.relationships(zip.mainPart()).first("glossaryDocument");
                Element root = g == null || g.part() == null || !zip.exists(g.part()) ? null
                        : zip.xml(g.part()).getDocumentElement();
                List<Element> parts = root == null ? List.of() : Dom.kids(Dom.kid(root, W, "docParts"), W, "docPart");
                for (Element part : parts) {
                    if (placeholders.size() >= 1000) {
                        break;
                    }
                    Element name = Dom.kid(Dom.kid(part, W, "docPartPr"), W, "name");
                    Element body = Dom.kid(part, W, "docPartBody");
                    if (name != null && body != null) {
                        placeholders.putIfAbsent(name.getAttributeNS(W, "val"), firstParagraph(body));
                    }
                }
            } catch (InterruptedIOException e) {
                throw e;
            } catch (IOException | RuntimeException e) {
                return placeholders.get(docPart);
            }
        }
        return placeholders.get(docPart);
    }

    private static String firstParagraph(Element body) {
        Element p = Dom.kid(body, W, "p");
        StringBuilder b = new StringBuilder();
        NodeList all = p == null ? null : p.getElementsByTagNameNS(W, "*");
        for (int i = 0; all != null && i < all.getLength() && b.length() < 4096; i++) {
            Node n = all.item(i);
            if ("t".equals(n.getLocalName())) {
                b.append(n.getTextContent());
            } else if ("tab".equals(n.getLocalName()) && "r".equals(n.getParentNode().getLocalName())) {
                b.append('\t');
            }
        }
        return b.toString();
    }

    private void put(String id, String type) throws InterruptedIOException {
        try {
            Relationship r = zip.packageRelationships().first(type);
            if (r != null && r.part() != null && zip.exists(r.part())) {
                stores.put(id, zip.xml(r.part()));
            }
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            stores.remove(id);
        }
    }
}
