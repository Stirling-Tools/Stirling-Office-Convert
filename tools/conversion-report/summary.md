# Conversion results: Office Convert and LibreOffice

Office Convert and LibreOffice 26.2 converted the same 50,636 files each, over 32 corpora and two public benchmarks
(olmOCR-Bench and ICDAR 2013). Every file was converted by a fresh process in a locked-down container (no network,
read-only, no capabilities, 4 CPUs and 4 GB). A sample of up to 30 files per corpus and conversion was also scored for
fidelity: page renders, layout, text order, pages, images and links. Each corpus has its own page, linked under
[Corpora](#corpora). Regenerate with `tools/conversion-report/run.sh`, `fidelity.sh` and `report.py`.

## Where Office Convert leads

- **It converts more.** 99.5% of all conversions produced output, against 90.9% for LibreOffice. LibreOffice has no
  PDF to Excel, CSV or PDF/A-2u, and does not open XPS, PSD, OFD, UOF, e-mail or MHTML, so 8.1% of the files converted
  to PDF are refused.
- **PDF to HTML, Markdown, text and EPUB keep the text.** Office Convert keeps 93–94% of the words. LibreOffice's output
  is empty: it imports a PDF as positioned drawing frames, and those exports drop them. On olmOCR-Bench, Office Convert
  scores 46.9% and LibreOffice 31.2%, all of it from tests that pass when text is left out.
- **PDF/A is faithful and valid.** 99.5–99.9% of Office Convert's PDF/A converts cleanly, keeps all the text and looks
  the same (visual 0.98–1.00). LibreOffice redraws each page: 87–97% of the text kept, visual 0.89–0.92, every link
  lost, and 3.8% of its PDF/A-1b fails veraPDF.
- **PDF to Word looks closer to the source.** Visual 0.75 against 0.45: LibreOffice's Word files render shifted by
  about 1 cm. Office Convert keeps 62% of links, LibreOffice none.
- **Fewer failures.** 4 invalid outputs out of 50,636 for Office Convert, and no crashes or timeouts. LibreOffice had
  195 timeouts, 38 crashes and 39 invalid PDF/A files.
- **Tables.** On ICDAR 2013, Office Convert's workbooks hold 82% of the real cell relationships (F1 0.755).
  LibreOffice cannot make a workbook from a PDF.
- **A steadier slow end.** 95% of Office Convert's conversions finish within 0.6–2.1 s. LibreOffice's slowest 5% take
  up to 4.6 s.

- **Office files to PDF keep their text.** Both engines keep about 96% of the words of the Word, Excel,
  PowerPoint and OpenDocument files they convert (96.9% against 96.3%), and Office Convert also opens the XPS, PSD,
  OFD, UOF, e-mail and web archive files LibreOffice refuses.

## Where LibreOffice leads

- **Typical speed and CPU.** A typical LibreOffice conversion takes 170–230 ms against 370–670 ms, and a fifth of
  the CPU or less. Office Convert starts a Java process per file, which is most of that gap.
- **Text in Word and PowerPoint.** LibreOffice keeps a little more of the text: 95.9% against 93.0% in Word, 97.2%
  against 94.2% in PowerPoint. It keeps 2 points more on 786 Word files, Office Convert on 109.
- **PowerPoint layout.** Words stay nearer their place (0.84 against 0.72), although Office Convert's slides look closer
  (visual 0.81 against 0.76).
- **Text in SVG.** LibreOffice keeps 97% of the text as text. Office Convert draws Type 3 and other fonts that cannot
  become web fonts as outlines (62%). But LibreOffice exports only the first page, so visual is 0.46 against 0.72.

## Office Convert's own weak points

- **No OCR.** Old scans pass 13.3% of olmOCR-Bench's tests.
- **Running headers, footers and page numbers stay in.** 38.6% of the header and footer tests pass, and 29.0% of the
  long tiny-text tests.
- **PDF to Excel adds text that isn't a table.** ICDAR 2013 precision is 70%. CSV keeps 55% of the text by design: it
  holds tables only.
- **Converting to PDF,** Office Convert's pages agree with LibreOffice's render at 0.73 visual and 0.71 layout. That is
  agreement, not correctness, but the lowest-scoring files are the place to look for layout gaps.
