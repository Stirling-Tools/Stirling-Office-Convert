package stirling.software.officeconvert.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.util.AreaReference;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFTable;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackagedXlsxTest {

    @TempDir
    Path dir;

    @Test
    void packagedCliConvertsSheetWithBuiltInTableStyle() throws Exception {
        Path input = dir.resolve("table.xlsx");
        try (XSSFWorkbook book = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(input)) {
            XSSFSheet sheet = book.createSheet("Data");
            String[][] rows = {{"Name", "Count"}, {"Apples", "3"}, {"Pears", "5"}};
            for (int r = 0; r < rows.length; r++) {
                XSSFRow row = sheet.createRow(r);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            XSSFTable table = sheet.createTable(new AreaReference("A1:B3", SpreadsheetVersion.EXCEL2007));
            table.setName("Fruit");
            table.setDisplayName("Fruit");
            table.getCTTable().addNewTableStyleInfo().setName("TableStyleMedium2");
            table.getCTTable().getTableStyleInfo().setShowRowStripes(true);
            book.write(out);
        }
        Path output = dir.resolve("table.pdf");
        Path log = dir.resolve("cli.log");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx256m", "-jar", System.getProperty("officeconvert.packagedJar"), input.toString(), "-o",
                output.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "Packaged CLI did not finish within 60 seconds");
            assertEquals(0, process.exitValue(), Files.readString(log));
        } finally {
            process.destroyForcibly();
        }
        assertTrue(Files.isRegularFile(output), Files.readString(log));
        try (PDDocument doc = Loader.loadPDF(output.toFile())) {
            assertTrue(doc.getNumberOfPages() > 0);
        }
    }
}
