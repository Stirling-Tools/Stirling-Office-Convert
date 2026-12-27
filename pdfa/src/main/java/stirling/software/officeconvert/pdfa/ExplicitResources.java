package stirling.software.officeconvert.pdfa;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;

final class ExplicitResources {

    private ExplicitResources() {}

    static void run(ContentGraph graph) throws IOException {
        Map<COSDictionary, Integer> owners = new IdentityHashMap<>();
        for (ContentGraph.Node n : graph.nodes()) {
            if (n.resources() != null) {
                owners.merge(n.resources(), 1, Integer::sum);
            }
        }
        Map<COSDictionary, COSDictionary> repaired = new IdentityHashMap<>();
        List<ContentGraph.Node> nodes = graph.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            ContentGraph.Node n = nodes.get(i);
            if (n.resources() == null && n.kind() != ContentGraph.Kind.GLYPH
                    && n.owner().getDictionaryObject(COSName.RESOURCES) == null) {
                n.owner().setItem(COSName.RESOURCES, new COSDictionary());
                continue;
            }
            if (n.resources() == null || n.kind() == ContentGraph.Kind.GLYPH
                    || n.owner().getDictionaryObject(COSName.RESOURCES) != null) {
                COSDictionary parent = graph.parentResources(n.owner());
                if (parent != null && n.resources() != null && n.kind() != ContentGraph.Kind.GLYPH) {
                    COSDictionary own = inherit(n.resources(), owners.get(n.resources()) > 1,
                            repaired.getOrDefault(parent, parent), used(n.streams()), n.owner(), repaired);
                    if (own != n.resources()) {
                        graph.replaceResources(i, own);
                    }
                }
                continue;
            }
            COSDictionary res = n.kind() == ContentGraph.Kind.PAGE ? n.resources()
                    : repaired.getOrDefault(n.resources(), n.resources());
            n.owner().setItem(COSName.RESOURCES, n.kind() == ContentGraph.Kind.PAGE ? res
                    : subset(res, used(n.streams()), n.owner()));
        }
        for (Map.Entry<COSDictionary, COSDictionary> e : graph.type3Fonts().entrySet()) {
            COSDictionary font = e.getKey();
            if (e.getValue() == null || font.getDictionaryObject(COSName.RESOURCES) != null) {
                continue;
            }
            List<COSStream> glyphs = new ArrayList<>();
            COSDictionary procs = ContentGraph.dict(font.getDictionaryObject(COSName.CHAR_PROCS));
            if (procs != null) {
                for (COSBase v : procs.getValues()) {
                    COSBase s = v instanceof COSObject o ? o.getObject() : v;
                    if (s instanceof COSStream stream) {
                        glyphs.add(stream);
                    }
                }
            }
            font.setItem(COSName.RESOURCES, subset(e.getValue(), used(glyphs), font));
        }
    }

    private static Set<COSName> used(List<COSStream> streams) throws IOException {
        Set<COSName> names = new HashSet<>();
        try {
            for (Object t : ContentTokens.parse(streams)) {
                if (t instanceof COSName n) {
                    names.add(n);
                } else if (t instanceof Operator op && op.getImageParameters() != null
                        && op.getImageParameters().getDictionaryObject(COSName.CS) instanceof COSName cs) {
                    names.add(cs);
                }
            }
        } catch (IOException e) {
            Decoded.rethrowFatal(e);
            return null;
        }
        return names;
    }

    private static COSDictionary inherit(COSDictionary own, boolean shared, COSDictionary parent, Set<COSName> used,
            COSDictionary self, Map<COSDictionary, COSDictionary> repaired) {
        if (used == null || used.isEmpty()) {
            return own;
        }
        COSDictionary target = own;
        for (COSName kind : parent.keySet()) {
            if (!(parent.getDictionaryObject(kind) instanceof COSDictionary from) || from instanceof COSStream) {
                continue;
            }
            COSDictionary to = ContentGraph.dict(target.getDictionaryObject(kind));
            boolean local = false;
            for (COSName k : used) {
                COSBase v = from.getDictionaryObject(k);
                if (v == null || v == self || to != null && to.getDictionaryObject(k) != null) {
                    continue;
                }
                if (shared && target == own) {
                    target = copy(own);
                    self.setItem(COSName.RESOURCES, target);
                    repaired.putIfAbsent(own, target);
                }
                if (!local) {
                    to = to == null ? new COSDictionary() : copy(to);
                    target.setItem(kind, to);
                    local = true;
                }
                to.setItem(k, from.getItem(k));
            }
        }
        return target;
    }

    private static COSDictionary copy(COSDictionary d) {
        COSDictionary c = new COSDictionary();
        c.addAll(d);
        return c;
    }

    private static COSDictionary subset(COSDictionary res, Set<COSName> used, COSDictionary self) {
        COSDictionary out = new COSDictionary();
        for (COSName kind : res.keySet()) {
            COSBase v = res.getDictionaryObject(kind);
            if (v instanceof COSDictionary d && !(v instanceof COSStream)) {
                COSDictionary part = new COSDictionary();
                for (COSName k : d.keySet()) {
                    if ((used == null || used.contains(k)) && d.getDictionaryObject(k) != self) {
                        part.setItem(k, d.getItem(k));
                    }
                }
                if (part.size() > 0) {
                    out.setItem(kind, part);
                }
            } else if (v != null) {
                out.setItem(kind, res.getItem(kind));
            }
        }
        return out;
    }
}
