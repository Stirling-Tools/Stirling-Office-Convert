package stirling.software.officeconvert;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;

class PdfFuzzTest {

    // Runs the corpus in regression mode; JAZZER_FUZZ=1 turns it into a real fuzzing run
    @FuzzTest(maxDuration = "5m")
    void convertsArbitraryPdfBytes(FuzzedDataProvider data) {
        OfficeConvert.Format format = data.pickValue(OfficeConvert.Format.values());
        byte[] pdf = data.consumeRemainingAsBytes();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            OfficeConvert.convert(doc, new ByteArrayOutputStream(), format, OfficeConvert.Settings.defaults());
        } catch (IOException expected) {
            // malformed input is reported as IOException; anything else is a finding
        }
    }
}
