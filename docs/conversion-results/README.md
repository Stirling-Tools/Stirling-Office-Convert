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

## Machine

| | |
|---|---|
| CPU | Apple M5 Pro |
| Host cores | 18 |
| Host RAM (GB) | 48 |
| Each run in | docker --cpus=4 --memory=4g |
| Cores per run | 4 |
| OS | Linux 7.0.12-linuxkit |
| Arch | aarch64 |
| Java | Eclipse Adoptium 25.0.5+8-LTS |
| Office Convert commit | 22c0df86 |
| Timeout per file (s) | 120 |
| Office Convert | Office Convert 22c0df86 |
| LibreOffice | LibreOffice 26.2.6.3 620(Build:3) |
| Run | 2026-12-03 22:21 to 2026-12-04 21:16 UTC |

One file converts at a time in each container, and up to eight containers ran side by side on the same machine.

## Overview

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 4684 | 99.7% | 99.5% | 0.3% | 0.0% | 93.0% | 666 ms | 1.5 s | 1.4 s | 130 MB | 278 MB | 8 |
| PDF to Word (DOCX) | LibreOffice | 4684 | 99.1% | 99.1% | 0.3% | 0.6% | 95.9% | 219 ms | 2.8 s | 201 ms | 151 MB | 300 MB | 4 |
| PDF to PowerPoint (PPTX) | Office Convert | 3156 | 99.5% | 99.1% | 0.5% | 0.0% | 94.2% | 669 ms | 2.1 s | 1.4 s | 135 MB | 322 MB | 10 |
| PDF to PowerPoint (PPTX) | LibreOffice | 3156 | 99.4% | 99.4% | 0.5% | 0.1% | 97.2% | 214 ms | 1.9 s | 172 ms | 142 MB | 298 MB | 14 |
| PDF to Excel (XLSX) | Office Convert | 1158 | 100.0% | 100.0% | 0.0% | 0.0% | 75.2% | 568 ms | 923 ms | 1.2 s | 122 MB | 183 MB | 8 |
| PDF to Excel (XLSX) | LibreOffice | 1158 | not supported | | | | | | | | | | |
| PDF to CSV | Office Convert | 1158 | 100.0% | 100.0% | 0.0% | 0.0% | 55.3% | 521 ms | 874 ms | 1.1 s | 121 MB | 181 MB | 8 |
| PDF to CSV | LibreOffice | 1158 | not supported | | | | | | | | | | |
| PDF to HTML | Office Convert | 4684 | 99.7% | 99.5% | 0.3% | 0.0% | 93.2% | 666 ms | 1.5 s | 1.4 s | 130 MB | 290 MB | 8 |
| PDF to HTML | LibreOffice | 4684 | 99.1% | 99.1% | 0.3% | 0.6% | 0.0% | 234 ms | 3.1 s | 217 ms | 151 MB | 266 MB | 4 |
| PDF to Markdown | Office Convert | 4684 | 99.7% | 99.5% | 0.3% | 0.0% | 94.0% | 623 ms | 1.5 s | 1.4 s | 129 MB | 280 MB | 8 |
| PDF to Markdown | LibreOffice | 4684 | 99.1% | 99.1% | 0.3% | 0.6% | 0.0% | 172 ms | 1.9 s | 159 ms | 142 MB | 233 MB | 5 |
| PDF to text | Office Convert | 4559 | 99.7% | 99.6% | 0.3% | 0.0% | 93.9% | 616 ms | 1.2 s | 1.3 s | 126 MB | 237 MB | 10 |
| PDF to text | LibreOffice | 4559 | 99.1% | 99.1% | 0.3% | 0.6% | 0.0% | 172 ms | 1.9 s | 140 ms | 142 MB | 236 MB | 5 |
| PDF to EPUB | Office Convert | 3156 | 99.5% | 99.3% | 0.5% | 0.0% | 94.0% | 673 ms | 1.7 s | 1.5 s | 137 MB | 293 MB | 11 |
| PDF to EPUB | LibreOffice | 3156 | 98.5% | 98.5% | 0.5% | 1.0% | 0.1% | 219 ms | 4.6 s | 199 ms | 155 MB | 468 MB | 4 |
| PDF to SVG | Office Convert | 3156 | 99.5% | 99.5% | 0.5% | 0.0% | 61.9% | 369 ms | 1.1 s | 696 ms | 112 MB | 292 MB | 18 |
| PDF to SVG | LibreOffice | 3156 | 96.2% | 96.2% | 2.9% | 0.9% | 97.3% | 176 ms | 4.3 s | 166 ms | 142 MB | 300 MB | 5 |
| PDF to PDF/A-1b | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 100.0% | 418 ms | 1.4 s | 862 ms | 113 MB | 283 MB | 48 |
| PDF to PDF/A-1b | LibreOffice | 780 | 95.9% | 95.9% | 0.3% | 3.8% | 87.2% | 216 ms | 2.9 s | 180 ms | 143 MB | 619 MB | 6 |
| PDF to PDF/A-2b | Office Convert | 3936 | 99.5% | 99.5% | 0.5% | 0.1% | 100.0% | 374 ms | 634 ms | 753 ms | 108 MB | 168 MB | 23 |
| PDF to PDF/A-2b | LibreOffice | 3936 | 99.2% | 99.2% | 0.4% | 0.3% | 97.3% | 177 ms | 2.0 s | 168 ms | 142 MB | 289 MB | 12 |
| PDF to PDF/A-2u | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 99.9% | 425 ms | 668 ms | 818 ms | 109 MB | 143 MB | 27 |
| PDF to PDF/A-2u | LibreOffice | 780 | not supported | | | | | | | | | | |
| PDF to PDF/A-3b | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 100.0% | 420 ms | 623 ms | 799 ms | 108 MB | 141 MB | 28 |
| PDF to PDF/A-3b | LibreOffice | 780 | 99.0% | 99.0% | 0.3% | 0.8% | 96.7% | 216 ms | 1.7 s | 177 ms | 142 MB | 250 MB | 11 |
| PDF to PDF/A-4 | Office Convert | 780 | 99.7% | 99.7% | 0.1% | 0.1% | 100.0% | 370 ms | 583 ms | 722 ms | 108 MB | 142 MB | 30 |
| PDF to PDF/A-4 | LibreOffice | 780 | 98.1% | 98.1% | 0.3% | 1.7% | 96.7% | 215 ms | 1.7 s | 175 ms | 143 MB | 250 MB | 11 |
| To PDF | Office Convert | 13185 | 99.2% | 98.6% | 0.8% | 0.0% | 96.8% | 620 ms | 2.0 s | 1.1 s | 122 MB | 243 MB | 56 |
| To PDF | LibreOffice | 13185 | 91.7% | 91.7% | 8.1% | 0.2% | 96.3% | 215 ms | 1.7 s | 170 ms | 150 MB | 272 MB | 74 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Head to head

| Conversion | Against | Files | Office Convert text kept | Other text kept | Office Convert better | Other better | Level |
|---|---|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | LibreOffice | 3437 | 93.0% | 95.9% | 109 | 786 | 2542 |
| PDF to PowerPoint (PPTX) | LibreOffice | 2122 | 94.2% | 97.2% | 71 | 447 | 1604 |
| PDF to HTML | LibreOffice | 3436 | 93.2% | 0.0% | 3430 | 0 | 6 |
| PDF to Markdown | LibreOffice | 3436 | 94.0% | 0.0% | 3435 | 0 | 1 |
| PDF to text | LibreOffice | 3312 | 93.9% | 0.0% | 3305 | 0 | 7 |
| PDF to EPUB | LibreOffice | 2102 | 94.0% | 0.1% | 2099 | 0 | 3 |
| PDF to SVG | LibreOffice | 2049 | 62.3% | 97.3% | 23 | 1516 | 510 |
| PDF to PDF/A-1b | LibreOffice | 645 | 100.0% | 87.2% | 173 | 1 | 471 |
| PDF to PDF/A-2b | LibreOffice | 2782 | 100.0% | 97.4% | 407 | 1 | 2374 |
| PDF to PDF/A-3b | LibreOffice | 666 | 100.0% | 96.7% | 93 | 1 | 572 |
| PDF to PDF/A-4 | LibreOffice | 659 | 100.0% | 96.7% | 93 | 1 | 565 |
| To PDF | LibreOffice | 6547 | 96.9% | 96.3% | 431 | 238 | 5878 |

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 310 | 1.00 | 0.75 | 0.73 | 0.94 | 0.97 | 0.89 | 0.96 | 0.84 | 0.62 |
| PDF to Word (DOCX) | LibreOffice | 308 | 1.00 | 0.45 | 0.71 | 0.81 | 0.91 | 0.75 | 1.00 | 0.87 | 0.00 |
| PDF to PowerPoint (PPTX) | Office Convert | 250 | 1.00 | 0.81 | 0.72 | 0.95 | 0.96 | 0.91 | 1.00 | 0.88 | 0.79 |
| PDF to PowerPoint (PPTX) | LibreOffice | 250 | 1.00 | 0.76 | 0.84 | 0.91 | 0.92 | 0.86 | 1.00 | 0.88 | 0.00 |
| PDF to Excel (XLSX) | Office Convert | 90 | 1.00 | – | – | 0.83 | 0.81 | 0.65 | – | 0.00 | 0.00 |
| PDF to CSV | Office Convert | 90 | – | – | – | 0.45 | 0.92 | 0.29 | – | – | – |
| PDF to HTML | Office Convert | 310 | – | – | – | 0.94 | 0.95 | 0.84 | – | 0.85 | 0.62 |
| PDF to HTML | LibreOffice | 309 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | 0.00 |
| PDF to Markdown | Office Convert | 310 | – | – | – | 0.95 | 0.96 | 0.84 | – | 0.87 | 0.62 |
| PDF to Markdown | LibreOffice | 309 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to text | Office Convert | 280 | – | – | – | 0.95 | 0.96 | 0.86 | – | – | – |
| PDF to text | LibreOffice | 279 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 250 | 1.00 | – | – | 0.95 | 0.86 | 0.85 | – | 0.89 | 0.79 |
| PDF to EPUB | LibreOffice | 247 | 1.00 | – | – | 0.00 | 0.07 | 0.00 | – | 0.00 | 0.00 |
| PDF to SVG | Office Convert | 250 | – | 0.72 | – | – | – | – | 1.00 | 0.92 | 0.79 |
| PDF to SVG | LibreOffice | 242 | – | 0.46 | – | – | – | – | 0.68 | 0.87 | 0.57 |
| PDF to PDF/A-1b | Office Convert | 30 | 1.00 | 0.99 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-1b | LibreOffice | 28 | 1.00 | 0.91 | 0.79 | 0.83 | 0.89 | 0.80 | 1.00 | 0.98 | 0.00 |
| PDF to PDF/A-2b | Office Convert | 280 | 1.00 | 0.98 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-2b | LibreOffice | 280 | 1.00 | 0.89 | 0.87 | 0.93 | 0.94 | 0.89 | 1.00 | 0.96 | 0.00 |
| PDF to PDF/A-2u | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-3b | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-3b | LibreOffice | 30 | 1.00 | 0.92 | 0.92 | 0.96 | 0.97 | 0.93 | 1.00 | 1.00 | 0.00 |
| PDF to PDF/A-4 | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-4 | LibreOffice | 30 | 1.00 | 0.92 | 0.92 | 0.96 | 0.97 | 0.93 | 1.00 | 1.00 | 0.00 |
| To PDF | Office Convert | 529 | 1.00 | 0.73 | 0.71 | 0.98 | 0.98 | 0.93 | 0.96 | 0.84 | 0.95 |
| To PDF | LibreOffice | 152 | 1.00 | – | – | – | – | – | – | – | – |

Fidelity is scored on a sample of up to 30 files per corpus and conversion, the same files for every
engine, with poppler, qpdf, Ghostscript and LibreOffice in the same locked-down container. Scores are 0 to 1, higher is
better, averaged over the files where the measure applies. **Valid**: the output opens cleanly (zip test or qpdf check).
**Visual**: page renders compared as ink on a 40 by 52 grid; a missing page scores 0. **Layout**: share of source words
on the same page within 3% of their place. **Text recall** and **Text precision**: words of the source found in the
output, and words of the output found in the source. **Order**: share of source words in the same order. **Pages**:
page counts agree. **Images**: images in the output against the source, capped at 1. **Links**: source web links kept.
Word and PowerPoint output is rendered back to PDF with LibreOffice, which may favour LibreOffice's own files. For files
converted to PDF the reference is LibreOffice's own PDF of the source, so those scores show agreement with LibreOffice,
not correctness, and LibreOffice is not scored against itself. Layout is compared page by page, so one missing or extra
page zeroes every page after it.

## Public benchmarks

### olmOCR-Bench, PDF to Markdown

| Suite | Office Convert | LibreOffice |
|---|---:|---:|
| **Score** | **46.9%** | **31.2%** |
| arXiv maths | not scored | not scored |
| Headers and footers left out | 38.6% | 84.6% |
| Long tiny text | 29.0% | 79.2% |
| Multi-column reading order | 62.0% | 0.0% |
| Old scans | 13.3% | 23.4% |
| Old scans maths | not scored | not scored |
| Tables (cell neighbours and headings) | 52.2% | 0.0% |
| Baseline (output not blank, no runaway repeats) | 86.7% | 0.0% |

The score is the mean pass rate of the scored suites, as in the official benchmark. The maths suites need a KaTeX renderer and are not scored, so totals compare with each other but not with published olmOCR-Bench totals. Some header, footer, tiny-text and scan tests check that text is left out, which an empty output passes, so read those suites together with Baseline, which fails blank output. Fuzzy text matching is a standard-library port of the official checks and can differ slightly on tests that allow edits.

### ICDAR 2013 Table Competition, PDF to Excel

| Engine | Precision | Recall | F1 | Mean per document F1 |
|---|---:|---:|---:|---:|
| Office Convert | 70.3% | 81.7% | 0.755 | 0.632 |
| LibreOffice | not supported | | | |

The competition's structure measure: each non-empty cell's nearest neighbour to the right and below, compared by text with the ground truth over 125 documents. Every sheet is scored, so text kept outside tables counts against precision.

## Strengths and weaknesses by feature

Compared only on files both engines attempted, leaving out files the other engine does not
support. **Converted** is the share that produced output, **Text kept** the mean share of source words kept, **Visual**
the mean sampled visual score. **Better than usual** and **Worse than usual** list source features, covering at least
20 files, where Office Convert's lead or lag differs from its overall one for that conversion
by at least 0.05, with the gap on those files: they show where it pulls ahead or falls behind
relative to its usual standing, even when it leads overall.

### Against LibreOffice

| Conversion | Measure | Files | Office Convert | LibreOffice | Better than usual | Worse than usual |
|---|---|---:|---:|---:|---|---|
| PDF to Word (DOCX) | Converted | 4684 | 0.997 | 0.991 | `pages-100+` +0.18, `unreadable` +0.14 | – |
| PDF to Word (DOCX) | Text kept | 3437 | 0.930 | 0.959 | `producer-libreoffice` +0.13, `tagged` +0.03 | `mixed-page-sizes` -0.11, `little-text` -0.09 |
| PDF to Word (DOCX) | Visual | 290 | 0.766 | 0.450 | `little-text` +0.59, `landscape` +0.45, `producer-tex` +0.42, `pages-2-10` +0.37 | `size-<1m` +0.22, `images` +0.23, `producer-other` +0.24, `no-text-layer` +0.25 |
| PDF to PowerPoint (PPTX) | Converted | 3156 | 0.995 | 0.994 | `unreadable` +0.14 | – |
| PDF to PowerPoint (PPTX) | Text kept | 2122 | 0.942 | 0.972 | `producer-libreoffice` +0.14, `tagged` +0.04 | `mixed-page-sizes` -0.10 |
| PDF to PowerPoint (PPTX) | Visual | 245 | 0.814 | 0.765 | `producer-libreoffice` +0.12 | `no-text-layer` -0.05 |
| PDF to HTML | Converted | 4684 | 0.997 | 0.991 | `pages-100+` +0.21, `unreadable` +0.14, `size-<10m` +0.06 | – |
| PDF to HTML | Text kept | 3436 | 0.932 | 0.000 | `producer-word` +0.98 | `type3-fonts` +0.86 |
| PDF to Markdown | Converted | 4684 | 0.997 | 0.991 | `pages-100+` +0.18, `unreadable` +0.14 | – |
| PDF to Markdown | Text kept | 3436 | 0.940 | 0.000 | – | `type3-fonts` +0.87 |
| PDF to text | Converted | 4559 | 0.997 | 0.991 | `pages-100+` +0.18, `unreadable` +0.14 | – |
| PDF to text | Text kept | 3312 | 0.939 | 0.000 | – | `producer-ghostscript` +0.83, `type3-fonts` +0.84, `size-<10m` +0.89 |
| PDF to EPUB | Converted | 3156 | 0.995 | 0.985 | `pages-100+` +0.26, `unreadable` +0.14, `size-<10m` +0.09 | – |
| PDF to EPUB | Text kept | 2102 | 0.940 | 0.001 | – | `producer-ghostscript` +0.84, `type3-fonts` +0.87 |
| PDF to SVG | Converted | 3156 | 0.995 | 0.962 | `pages-100+` +0.23, `producer-ghostscript` +0.21, `type3-fonts` +0.21, `unreadable` +0.14, `size-<10m` +0.11 | – |
| PDF to SVG | Text kept | 2049 | 0.623 | 0.973 | `tagged` -0.06, `form-acroform` -0.08, `producer-office` -0.09, `producer-libreoffice` -0.11, `pages-100+` -0.12, `producer-word` -0.13, `pages-11-100` -0.16, `size-<10m` -0.18 | `producer-tex` -0.77, `type3-fonts` -0.61, `little-text` -0.44, `size-<100k` -0.43, `landscape` -0.43, `pages-1` -0.42 |
| PDF to SVG | Visual | 242 | 0.719 | 0.465 | `little-text` +0.61, `pages-2-10` +0.57, `tagged` +0.42, `landscape` +0.41, `producer-libreoffice` +0.37, `images` +0.36, `size-<1m` +0.33 | `pages-1` -0.03, `no-text-layer` +0.01, `unembedded-fonts` +0.03, `producer-tex` +0.18, `producer-other` +0.19 |
| PDF to PDF/A-1b | Converted | 780 | 0.999 | 0.959 | – | – |
| PDF to PDF/A-1b | Text kept | 669 | 1.000 | 0.876 | `little-text` +0.48, `size-<10m` +0.42, `landscape` +0.28, `images` +0.21, `producer-office` +0.20, `pages-11-100` +0.20 | `mixed-page-sizes` +0.00, `producer-word` +0.01, `pages-1` +0.06 |
| PDF to PDF/A-1b | Visual | 28 | 0.990 | 0.910 | – | – |
| PDF to PDF/A-2b | Converted | 3936 | 0.995 | 0.992 | `unreadable` +0.17, `pages-100+` +0.10 | – |
| PDF to PDF/A-2b | Text kept | 2788 | 1.000 | 0.974 | `producer-libreoffice` +0.15 | – |
| PDF to PDF/A-2b | Visual | 280 | 0.976 | 0.886 | `producer-tex` +0.15 | `unembedded-fonts` +0.02 |
| PDF to PDF/A-3b | Converted | 780 | 0.999 | 0.990 | – | – |
| PDF to PDF/A-3b | Text kept | 667 | 1.000 | 0.967 | `producer-libreoffice` +0.14 | – |
| PDF to PDF/A-3b | Visual | 30 | 0.999 | 0.922 | – | – |
| PDF to PDF/A-4 | Converted | 780 | 0.997 | 0.981 | – | – |
| PDF to PDF/A-4 | Text kept | 667 | 1.000 | 0.967 | `producer-libreoffice` +0.14 | – |
| PDF to PDF/A-4 | Visual | 30 | 0.999 | 0.922 | – | – |
| To PDF | Converted | 12184 | 0.999 | 0.993 | `size-10m+` +0.06, `ext-psd` +0.06 | – |
| To PDF | Text kept | 6547 | 0.969 | 0.963 | – | – |

## Biggest causes to fix

The 15 largest of 95 causes; every cause, its shared features and the won't-fix list are on [causes](causes.md).

| Cause | Files | Other engines also fail | Corpora | Shared features | Examples |
|---|---:|---:|---|---|---|
| PDF to SVG: text kept under 80% | 1143 | 6% of 1094 (all files 3%) | [tables](tables.md) 642, [govdocs1-pdf](govdocs1-pdf.md) 134, [tex](tex.md) 100, [unembedded](unembedded.md) 98 | `producer-tex` 21% vs 10% | govdocs1-pdf: `000/000016.pdf`<br>govdocs1-pdf: `000/000025.pdf`<br>govdocs1-pdf: `000/000028.pdf` |
| To PDF: text kept under 80% | 313 | 86% of 309 (all files 6%) | [office](office.md) 219, [govdocs1](govdocs1.md) 52, [office-lo](office-lo.md) 35, [text](text.md) 3 | `fields` 35% vs 11%; `ext-xlsx` 25% vs 10% | govdocs1: `002/002002.html`<br>govdocs1: `002/002894.html`<br>govdocs1: `002/002927.html` |
| PDF to Word (DOCX): text kept under 80% | 308 | 42% of 306 (all files 5%) | [olmocr-bench](olmocr-bench.md) 127, [tables](tables.md) 117, [pdfjs](pdfjs.md) 21, [govdocs1-pdf](govdocs1-pdf.md) 18 | – | olmocr: `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf`<br>olmocr: `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf`<br>olmocr-bench: `old_scans_math/2_pg189.pdf` |
| PDF to HTML: text kept under 80% | 287 | 100% of 286 (all files 100%) | [olmocr-bench](olmocr-bench.md) 127, [tables](tables.md) 108, [pdfjs](pdfjs.md) 20, [govdocs1-pdf](govdocs1-pdf.md) 10 | – | olmocr-bench: `old_scans_math/2_pg189.pdf`<br>olmocr-bench: `old_scans_math/2_pg238.pdf`<br>olmocr-bench: `old_scans_math/2_pg65.pdf` |
| PDF to text: text kept under 80% | 245 | 100% of 243 (all files 100%) | [olmocr-bench](olmocr-bench.md) 85, [tables](tables.md) 63, [govdocs1-pdf](govdocs1-pdf.md) 40, [pdfjs](pdfjs.md) 29 | – | govdocs1-pdf: `000/000746.pdf`<br>olmocr-bench: `old_scans_math/2_pg189.pdf`<br>olmocr-bench: `old_scans_math/2_pg238.pdf` |
| PDF to Markdown: text kept under 80% | 233 | 100% of 232 (all files 100%) | [olmocr-bench](olmocr-bench.md) 109, [tables](tables.md) 62, [govdocs1-pdf](govdocs1-pdf.md) 24, [pdfjs](pdfjs.md) 18 | – | olmocr-bench: `old_scans_math/2_pg189.pdf`<br>pdfjs: `repo/test/pdfs/issue16316.pdf`<br>pdfjs: `repo/test/pdfs/bug946506.pdf` |
| PDF to Markdown: olmOCR-Bench test failed (absent:headers_footers) | 211 | 100% of 211 (all files 100%) | [olmocr-bench](olmocr-bench.md) 211 | – | olmocr-bench: `headers_footers/fe8c6edb71bea08b67e7f8cdca813a0bbba04e6e_page_3.pdf`<br>olmocr-bench: `headers_footers/36456b9633b5673928677897b94734c9f50663f9_page_9.pdf`<br>olmocr-bench: `headers_footers/2922a0d2d1542d959a34d3f566779606b56b7bd7_page_6.pdf` |
| PDF to PowerPoint (PPTX): text kept under 80% | 157 | 26% of 156 (all files 3%) | [tables](tables.md) 112, [govdocs1-pdf](govdocs1-pdf.md) 13, [pdfjs](pdfjs.md) 12, [tex](tex.md) 8 | – | pdfjs: `repo/test/pdfs/issue16316.pdf`<br>olmocr: `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf`<br>govdocs1-pdf: `001/001770.pdf` |
| PDF to EPUB: text kept under 80% | 151 | 100% of 150 (all files 100%) | [tables](tables.md) 99, [pdfjs](pdfjs.md) 21, [govdocs1-pdf](govdocs1-pdf.md) 11, [tex](tex.md) 7 | – | pdfjs: `repo/test/pdfs/bug946506.pdf`<br>pdfjs: `repo/test/pdfs/issue16316.pdf`<br>govdocs1-pdf: `001/001770.pdf` |
| PDF to Markdown: olmOCR-Bench test failed (order:multi_column) | 139 | 100% of 139 (all files 100%) | [olmocr-bench](olmocr-bench.md) 139 | – | olmocr-bench: `multi_column/0925342e1efabb7957efa34203f65d3cbc4d_page_9_pg1.pdf`<br>olmocr-bench: `multi_column/0097571b436308f563a5808d45d0232255a2_page_7_pg1.pdf`<br>olmocr-bench: `multi_column/0b65b6a5c9e4533f7c7859dcbb1eede86907_page_4_pg1.pdf` |
| PDF to Markdown: olmOCR-Bench test failed (table:tables) | 122 | 100% of 122 (all files 100%) | [olmocr-bench](olmocr-bench.md) 122 | – | olmocr-bench: `tables/371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf`<br>olmocr-bench: `tables/7d3aedd0e1d18d0e6d96bcaafea3215bd835_pg8_pg1.pdf`<br>olmocr-bench: `tables/508eb2725fb94e86b737dd667ff4301ee252_pg13_pg1.pdf` |
| To PDF: partial output | 79 | 29% of 38 (all files 1%) | [xps-wds](xps-wds.md) 36, [govdocs1](govdocs1.md) 20, [office](office.md) 14, [wps](wps.md) 3 | `ext-oxps` 30% vs 2% | govdocs1: `000/000045.xls`<br>govdocs1: `000/000933.txt`<br>govdocs1: `000/000938.txt` |
| PDF to Word (DOCX): layout under 0.5 | 58 | 31% of 48 (all files 17%) | [olmocr-bench](olmocr-bench.md) 17, [govdocs1-pdf](govdocs1-pdf.md) 14, [olmocr](olmocr.md) 6, [own-pdf](own-pdf.md) 6 | `pages-11-100` 21% vs 8% | olmocr: `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf`<br>olmocr-bench: `old_scans_math/2_pg189.pdf`<br>pdfjs: `repo/test/pdfs/issue19802.pdf` |
| PDF to Word (DOCX): visual under 0.5 | 51 | 65% of 40 (all files 60%) | [govdocs1-pdf](govdocs1-pdf.md) 12, [tables](tables.md) 8, [pdfjs](pdfjs.md) 7, [olmocr-bench](olmocr-bench.md) 6 | – | olmocr: `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf`<br>pdfjs: `repo/test/pdfs/bug1844583.pdf`<br>pdfjs: `repo/test/pdfs/bug1871353.1.pdf` |
| PDF to PowerPoint (PPTX): layout under 0.5 | 49 | 31% of 49 (all files 12%) | [govdocs1-pdf](govdocs1-pdf.md) 9, [unembedded](unembedded.md) 9, [tex](tex.md) 9, [i18n](i18n.md) 7 | `producer-tex` 41% vs 10%; `tagged` 29% vs 12% | pdfjs: `repo/test/pdfs/issue19802.pdf`<br>olmocr: `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf`<br>olmocr: `0091c5b23fe54b3a7cbe5b0b8c26057b7d70_pg3_pg1.pdf` |

## Files to investigate

3971 Office Convert files across all corpora: [issues/all.tsv](issues/all.tsv). Each corpus also has its own list, linked below.

Every Office Convert file with an open problem is in a tab-separated worklist, one row per file and
conversion, worst first. A problem is a failure or refusal (`status:…`), partial output, text kept under
80% (`text`; not for CSV and Excel, which hold tables only), sampled fidelity with visual or layout
under 0.5 or text recall under 80%, a fidelity score
0.2 below the mean of its corpus and conversion (`<measure>-below-peers`), an olmOCR-Bench test failed
(`olmocr:<test>:<suite>`) or an ICDAR table under 0.5 precision or recall. Problems matched by
`expectations.tsv` move to [issues/waived.tsv](issues/waived.tsv) with their reason. Hashed corpora list the file's
digest. Rerun a worklist with `FILES=<worklist> run.sh`.

## Corpora

| Corpus | Source | Files | Conversions | File names | To investigate |
|---|---|---:|---|---|---:|
| [decks](decks.md) | Generated presentation decks | 10 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | published | [8](issues/decks.tsv) |
| [eml](eml.md) | SpamAssassin, Enron and mime4j e-mail | 218 | pdf | published | [0](issues/eml.tsv) |
| [epub](epub.md) | EPUB test suite | 33 | pdf | hashed | [2](issues/epub.tsv) |
| [govdocs1](govdocs1.md) | GovDocs1 (Digital Corpora), threads 000-002: real US government files found on the web | 1805 | pdf | published | [128](issues/govdocs1.tsv) |
| [govdocs1-pdf](govdocs1-pdf.md) | GovDocs1 (Digital Corpora), threads 000-002: real US government files found on the web | 726 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | published | [322](issues/govdocs1-pdf.tsv) |
| [i18n](i18n.md) | Generated multilingual documents | 49 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | published | [66](issues/i18n.tsv) |
| [icdar2013](icdar2013.md) | ICDAR 2013 Table Competition, corrected 2023 (CDLA-Permissive-2.0), cell-level ground truth | 125 | docx, xlsx, csv, html, md | published | [76](issues/icdar2013.tsv) |
| [markdown](markdown.md) | Public project READMEs and docs (MIT/Apache/CC) | 40 | pdf | published | [2](issues/markdown.tsv) |
| [mhtml](mhtml.md) | Wikipedia pages saved as MHTML (CC BY-SA) | 13 | pdf | published | [0](issues/mhtml.tsv) |
| [msg](msg.md) | Apache POI Outlook test messages (Apache-2.0) | 41 | pdf | published | [3](issues/msg.tsv) |
| [msg-omp](msg-omp.md) | outlook-message-parser test messages (Apache-2.0) | 29 | pdf | published | [0](issues/msg-omp.tsv) |
| [ofd](ofd.md) | ofdrw test documents (MIT) | 60 | pdf | published | [0](issues/ofd.tsv) |
| [office](office.md) | Mixed Office documents | 5350 | pdf | hashed | [241](issues/office.tsv) |
| [office-lo](office-lo.md) | Derived by LibreOffice from the Office set | 1538 | pdf | hashed | [44](issues/office-lo.tsv) |
| [olmocr](olmocr.md) | olmOCR-Bench sample PDFs (allenai) | 188 | docx, pptx, xlsx, csv, html, md, txt, epub, svg, pdfa-2b | published | [112](issues/olmocr.tsv) |
| [olmocr-bench](olmocr-bench.md) | olmOCR-Bench (allenai, ODC-BY-1.0): 1,403 single pages with 7,000 pass/fail tests | 1403 | docx, html, md, txt | published | [957](issues/olmocr-bench.tsv) |
| [own-pdf](own-pdf.md) | Office Convert's own generated bench PDFs (Word, LibreOffice, LaTeX, Chrome) | 124 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | published | [61](issues/own-pdf.tsv) |
| [pdfa-mix](pdfa-mix.md) | Mixed sample from the above plus downloaded real-world PDFs | 780 | pdfa-1b, pdfa-2b, pdfa-2u, pdfa-3b, pdfa-4 | hashed | [7](issues/pdfa-mix.tsv) |
| [pdfjs](pdfjs.md) | Mozilla pdf.js test suite (github.com/mozilla/pdf.js test/pdfs) | 1015 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | published | [280](issues/pdfjs.tsv) |
| [psd-12m](psd-12m.md) | TwelveMonkeys imageio-psd test files (BSD-3-Clause) | 36 | pdf | published | [1](issues/psd-12m.tsv) |
| [psd-tools](psd-tools.md) | psd-tools test files (MIT) | 363 | pdf | published | [2](issues/psd-tools.tsv) |
| [svg-resvg](svg-resvg.md) | resvg test suite (MIT/Apache-2.0) | 1901 | pdf | published | [0](issues/svg-resvg.tsv) |
| [svg-w3c](svg-w3c.md) | W3C SVG 1.1 test suite | 1139 | pdf | published | [0](issues/svg-w3c.tsv) |
| [tables](tables.md) | Generated spreadsheets rendered to PDF | 845 | docx, pptx, xlsx, csv, html, md, txt, epub, svg, pdfa-2b | published | [1250](issues/tables.tsv) |
| [tex](tex.md) | TeX-compiled samples | 101 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | hashed | [157](issues/tex.tsv) |
| [text](text.md) | Text and table files | 36 | pdf | hashed | [10](issues/text.tsv) |
| [unembedded](unembedded.md) | Generated PDFs with unembedded fonts | 98 | docx, pptx, html, md, txt, epub, svg, pdfa-2b | published | [139](issues/unembedded.tsv) |
| [uof-real](uof-real.md) | Public UOF samples (MIT/CC0) | 13 | pdf | published | [5](issues/uof-real.tsv) |
| [wps](wps.md) | WPS Office files derived from the Office set | 95 | pdf | hashed | [3](issues/wps.tsv) |
| [xps-gs](xps-gs.md) | Ghostscript xpswrite output of corpus PDFs | 91 | pdf | hashed | [2](issues/xps-gs.tsv) |
| [xps-tika](xps-tika.md) | Apache Tika test XPS (Apache-2.0) | 6 | pdf | published | [0](issues/xps-tika.tsv) |
| [xps-wds](xps-wds.md) | Microsoft Windows-driver-samples print XPS (MIT) | 378 | pdf | published | [93](issues/xps-wds.tsv) |
