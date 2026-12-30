package stirling.software.officeconvert.markdown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import stirling.software.officeconvert.model.Inline;
import stirling.software.officeconvert.model.Paragraph;
import stirling.software.officeconvert.model.RunStyle;
import stirling.software.officeconvert.model.Table;

class MarkdownBlocksTest {

    private static final RunStyle MONO = new RunStyle("Courier New", 10, false, false, false, false, 0, -1, 0, false);

    private static final RunStyle PLAIN = new RunStyle("Arial", 10, false, false, false, false, 0, -1, 0, false);

    private static Paragraph paragraph(String text, RunStyle style) {
        Paragraph p = new Paragraph();
        p.inlines.add(new Inline.Text(text, style, null, -1));
        return p;
    }

    private static String write(Paragraph... paragraphs) throws IOException {
        MarkdownBlocks blocks = new MarkdownBlocks(null);
        StringBuilder sb = new StringBuilder();
        for (Paragraph p : paragraphs) {
            blocks.paragraph(sb, p);
        }
        blocks.flush(sb);
        return sb.toString();
    }

    @Test
    void monospaceRunsBecomeOneIndentedCodeBlock() throws IOException {
        MarkdownBlocks blocks = new MarkdownBlocks(null);
        StringBuilder sb = new StringBuilder();
        String[][] lines = {{"server:", "0"}, {"port: 8080", "12"}, {"name: `x`", "12"}};
        for (String[] l : lines) {
            Paragraph p = new Paragraph();
            p.indentLeft = Float.parseFloat(l[1]);
            p.inlines.add(new Inline.Text(l[0], MONO, null, -1));
            blocks.paragraph(sb, p);
        }
        Paragraph after = new Paragraph();
        after.inlines.add(new Inline.Text("Plain *text*", new RunStyle("Arial", 10, false, false, false, false, 0, -1, 0, false), null, -1));
        blocks.paragraph(sb, after);
        assertEquals("```\nserver:\n  port: 8080\n  name: `x`\n```\n\nPlain \\*text\\*", sb.toString());
    }

    @Test
    void monospaceDocumentsStayParagraphs() throws IOException {
        MarkdownBlocks blocks = new MarkdownBlocks(null);
        blocks.bodyFont("Courier New");
        StringBuilder sb = new StringBuilder();
        Paragraph p = new Paragraph();
        p.inlines.add(new Inline.Text("INT. OFFICE - NIGHT", MONO, null, -1));
        blocks.paragraph(sb, p);
        assertEquals("`INT. OFFICE - NIGHT`", sb.toString());
    }

    @Test
    void textStaysLiteral() {
        assertEquals("&amp;copy; \\*x\\* a\\|b &lt;i>", MarkdownBlocks.escape("&copy; *x* a|b <i>"));
    }

    @Test
    void codeSpansOutlastTheirBackticksAndPipes() throws IOException {
        Table t = new Table();
        Table.Row row = new Table.Row();
        for (String text : new String[] {"c", "p|q ``x`` y"}) {
            Table.Cell cell = new Table.Cell();
            Paragraph p = new Paragraph();
            p.inlines.add(new Inline.Text(text, MONO, null, -1));
            cell.paragraphs.add(p);
            row.cells.add(cell);
        }
        t.rows.add(row);
        StringBuilder sb = new StringBuilder();
        new MarkdownBlocks(null).table(sb, t);
        String header = sb.toString().lines().findFirst().orElseThrow();
        assertEquals("| `c` | ```p\\|q ``x`` y``` |", header);
        assertTrue(sb.toString().contains("| --- | --- |"));
    }

    @Test
    void boldRunsThatDifferOnlyInColourStayOneStrongSpan() throws IOException {
        RunStyle bold = new RunStyle("Arial", 10, true, false, false, false, 0, -1, 0, false);
        RunStyle red = new RunStyle("Arial", 10, true, false, false, false, 0xFF0000, -1, 0, false);
        Paragraph p = paragraph("Total", bold);
        p.inlines.add(new Inline.Text("due", red, null, -1));
        assertEquals("**Totaldue**", write(p));
    }

    @Test
    void unicodeAndMonotypeFontNamesAreNotCode() throws IOException {
        RunStyle unicode = new RunStyle("Arial Unicode MS", 10, false, false, false, false, 0, -1, 0, false);
        assertEquals("Plain words", write(paragraph("Plain words", unicode)));
        RunStyle bold = new RunStyle("Lucida Sans Unicode", 10, true, false, false, false, 0, -1, 0, false);
        Paragraph p = paragraph("Some ", PLAIN);
        p.inlines.add(new Inline.Text("strong", bold, null, -1));
        assertEquals("Some **strong**", write(p));
        RunStyle script = new RunStyle("Monotype Corsiva", 10, false, true, false, false, 0, -1, 0, false);
        Paragraph heading = paragraph("A title", script);
        heading.style = "Heading1";
        assertEquals("# *A title*", write(heading));
        RunStyle menlo = new RunStyle("Menlo", 10, false, false, false, false, 0, -1, 0, false);
        Paragraph mixed = paragraph("Run ", PLAIN);
        mixed.inlines.add(new Inline.Text("ls -l", menlo, null, -1));
        assertEquals("Run `ls -l`", write(mixed));
        RunStyle web = new RunStyle("Monotype.com", 10, false, false, false, false, 0, -1, 0, false);
        Paragraph fixed = paragraph("Run ", PLAIN);
        fixed.inlines.add(new Inline.Text("ls -l", web, null, -1));
        assertEquals("Run `ls -l`", write(fixed));
    }

    @Test
    void codeInATextBoxStaysBeforeTheParagraphItFloatsAbove() throws IOException {
        Paragraph box = paragraph("x = 1", MONO);
        Paragraph p = paragraph("After the box", PLAIN);
        p.sourceBottom = 100;
        p.inlines.add(0, new Inline.TextBox(0, 10, 100, 20, -1, 0, 0, 0, java.util.List.of(box), -1, 0, false, false));
        assertEquals("```\nx = 1\n```\n\nAfter the box", write(p));
    }

    @Test
    void pipesOutsideTablesCannotStartATable() throws IOException {
        Paragraph p = paragraph("a | b", PLAIN);
        p.inlines.add(new Inline.Break());
        p.inlines.add(new Inline.Text(":-- | --:", PLAIN, null, -1));
        assertEquals("a \\| b  \n:-- \\| --:", write(p));
    }

    @Test
    void trailingHashStaysInTheHeading() throws IOException {
        Paragraph p = paragraph("Fix for issue #", PLAIN);
        p.style = "Heading2";
        assertEquals("## Fix for issue \\#", write(p));
    }

    @Test
    void listItemTextIsNotReadAsBlockSyntax() throws IOException {
        Paragraph p = paragraph("# of items", PLAIN);
        p.list = new Paragraph.ListRef(1, 0);
        assertEquals(MarkdownBlocks.MARK + "L1:0" + MarkdownBlocks.MARK + " \\# of items", write(p));
    }

    private static Paragraph item(String text, int level) {
        Paragraph p = paragraph(text, PLAIN);
        p.list = new Paragraph.ListRef(1, level);
        return p;
    }

    private static String mark(int level) {
        return MarkdownBlocks.MARK + "L1:" + level + MarkdownBlocks.MARK + " ";
    }

    @Test
    void nestedItemsAfterAParagraphStartAtTheMargin() throws IOException {
        String md = write(item("one", 0), item("a", 1), paragraph("Between", PLAIN), item("b", 1), item("c", 1),
                item("two", 0), item("d", 1));
        assertEquals(mark(0) + "one\n    " + mark(1) + "a\n\nBetween\n\n" + mark(1) + "b\n" + mark(1) + "c\n"
                + mark(0) + "two\n    " + mark(1) + "d", md);
    }

    @Test
    void unbrokenListsKeepOneIndentStepPerLevel() throws IOException {
        String md = write(item("a", 0), item("b", 1), item("c", 2), item("d", 1), item("e", 0));
        assertEquals(mark(0) + "a\n    " + mark(1) + "b\n        " + mark(2) + "c\n    " + mark(1) + "d\n"
                + mark(0) + "e", md);
    }

    @Test
    void aListThatStartsDeepIsIndentedFromItsShallowestItem() throws IOException {
        String md = write(item("a", 2), item("b", 1), item("c", 2));
        assertEquals(mark(2) + "a\n" + mark(1) + "b\n    " + mark(2) + "c", md);
    }

    @Test
    void wrappedLinesOfAResumedItemStayUnderItsMarker() throws IOException {
        Paragraph wrapped = item("b", 1);
        wrapped.inlines.add(new Inline.Break());
        wrapped.inlines.add(new Inline.Text("more", PLAIN, null, -1));
        assertEquals("Between\n\n" + mark(1) + "b  \n  more", write(paragraph("Between", PLAIN), wrapped));
    }

    @Test
    void aNestedItemBelowItsFloatingBoxStartsAtTheMargin() throws IOException {
        Paragraph nested = item("b", 1);
        nested.sourceBottom = 100;
        Paragraph box = paragraph("Box", PLAIN);
        nested.inlines.add(0, new Inline.TextBox(0, 10, 100, 20, -1, 0, 0, 0, java.util.List.of(box), -1, 0, false, false));
        assertEquals(mark(0) + "a\n\nBox\n\n" + mark(1) + "b", write(item("a", 0), nested));
    }

    @Test
    void longCodeListingsAreWrittenAsTheyGo() throws IOException {
        MarkdownBlocks blocks = new MarkdownBlocks(null);
        StringBuilder sb = new StringBuilder();
        String line = "x".repeat(99);
        for (int i = 0; i < 20_000 && sb.isEmpty(); i++) {
            blocks.paragraph(sb, paragraph(line, MONO));
        }
        assertTrue(sb.toString().startsWith("```\n" + line + "\n"), sb.length() + " chars written");
    }
}
