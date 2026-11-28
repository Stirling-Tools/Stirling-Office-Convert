package stirling.software.officeconvert;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;

import stirling.software.officeconvert.extract.PageTooComplexException;

class PdfFuzzTest {

    // Runs the corpus in regression mode; JAZZER_FUZZ=1 turns it into a real fuzzing run
    @FuzzTest(maxDuration = "5m")
    void convertsArbitraryPdfBytes(FuzzedDataProvider data) throws IOException {
        OfficeConvert.Format format = data.pickValue(OfficeConvert.Format.values());
        Path pdf = Files.createTempFile("fuzz", ".pdf");
        Path out = Files.createTempFile("fuzz", ".out");
        try {
            Files.write(pdf, data.consumeRemainingAsBytes());
            OfficeConvert.convert(pdf, out, format, OfficeConvert.Settings.defaults());
        } catch (IOException | PageTooComplexException expected) {
            // the converter's documented rejections; anything else is a finding
        } finally {
            Files.deleteIfExists(pdf);
            Files.deleteIfExists(out);
        }
    }
}
