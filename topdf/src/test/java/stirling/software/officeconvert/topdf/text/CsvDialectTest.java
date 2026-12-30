package stirling.software.officeconvert.topdf.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

class CsvDialectTest {

    static final CsvDialect SEMICOLON = new CsvDialect(';', false);

    @Test
    void aSeparatorThatSplitsEveryRowAlikeIsFoundWhenCommasDoNot() throws IOException {
        assertEquals(SEMICOLON, CsvDialect.of("Name;Amount\nAnna;1,50\nBob;2\n", true));
        assertEquals(new CsvDialect('\t', false), CsvDialect.of("a\tb, c\r\nd\te\r\n", true));
        assertEquals(SEMICOLON, CsvDialect.of("a;b\tc\nd;e\tf\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("a,b;c\nd,e;f\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("a;b\nc\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("a;b\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("", true));
    }

    @Test
    void quotedSeparatorsAndLineBreaksAndBlankLinesAreNotCounted() throws IOException {
        assertEquals(SEMICOLON, CsvDialect.of("a;\"two\nlines; here\";c\n\n;;\n1;2;3\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("id,note\n1,\"a;b\"\n2,\"c;d\"\n", true));
    }

    @Test
    void aSeparatorThatOnlyLeadsOrEndsEachLineSplitsNothing() throws IOException {
        assertEquals(CsvDialect.COMMA, CsvDialect.of("call(a, b);\nrun();\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("\ta,b\n\tc\n", true));
        assertEquals(SEMICOLON, CsvDialect.of("key;\nname;value\n", true));
    }

    @Test
    void onlyTheFirstWholeRowsAreSampled() throws IOException {
        assertEquals(SEMICOLON, CsvDialect.of("a;b\n".repeat(CsvDialect.SAMPLE_ROWS) + "ragged\n", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("a;b\n".repeat(CsvDialect.SAMPLE_ROWS - 1) + "ragged\n", true));
        assertEquals(SEMICOLON, CsvDialect.of("a;b\nc;d\ne", false));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("a;b\nc;d\ne", true));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("a;b\nc;d", false));
    }

    @Test
    void aSampleCutInsideAQuotedFieldDoesNotCountTheLinesInIt() throws IOException {
        String note = "1,\"first; line\nsecond; line\nthird; line\nfourth";
        assertEquals(CsvDialect.COMMA, CsvDialect.of("id,note\n" + note, false));
        assertEquals(CsvDialect.COMMA, CsvDialect.of(note, false));
        assertEquals(CsvDialect.COMMA, CsvDialect.of("id,note\n0,\"a\"\n" + note, false));
        assertEquals(SEMICOLON, CsvDialect.of("id;note\n0;x\n1;\"first, line\nsecond, line\nthird", false));
        assertEquals(SEMICOLON, CsvDialect.of("id;note\n1;\"a, b\nc\"\n2;x\n", true));
        String quoteAfterComma = "id;note\n1;\"a,\"\n" + "2;other\n".repeat(50);
        assertEquals(SEMICOLON, CsvDialect.of(quoteAfterComma, false));
        assertEquals(new CsvDialect('\t', false), CsvDialect.of(quoteAfterComma.replace(';', '\t'), false));
    }

    @Test
    void aSepLineNamesOneVisibleCharacterOrATab() throws IOException {
        assertEquals(new CsvDialect('|', true), CsvDialect.of("sep=|\na,b\n", true));
        assertEquals(new CsvDialect(';', true), CsvDialect.of("\"Sep=;\"", true));
        assertEquals(new CsvDialect('\t', true), CsvDialect.of("sep=\t\r\n", true));
        assertEquals(new CsvDialect(',', true), CsvDialect.of("sep=,\na;b\nc;d\n", true));
        String[] others = {"sep=\"\n", "sep= \n", "sep=;;\n", "sep=\n", " sep=;\n", "\"sep=;\n", "x\nsep=;\n"};
        for (String not : others) {
            assertEquals(CsvDialect.COMMA, CsvDialect.of(not, true), not);
        }
    }
}
