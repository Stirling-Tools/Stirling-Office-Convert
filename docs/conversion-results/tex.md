# tex

[All results](README.md) · machine `m5pro`

**Source:** TeX-compiled samples  
**Files:** 101  
**File names:** hashed (not a public corpus)  
**To investigate:** [157 files](issues/tex.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 93.8% | 519 ms | 627 ms | 1.1 s | 120 MB | 130 MB | 3 |
| PDF to Word (DOCX) | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 94.6% | 117 ms | 170 ms | 112 ms | 145 MB | 148 MB | 10 |
| PDF to PowerPoint (PPTX) | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 93.7% | 521 ms | 668 ms | 1.1 s | 123 MB | 132 MB | 3 |
| PDF to PowerPoint (PPTX) | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 94.5% | 166 ms | 171 ms | 121 ms | 139 MB | 142 MB | 10 |
| PDF to HTML | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 92.9% | 524 ms | 666 ms | 1.1 s | 122 MB | 134 MB | 3 |
| PDF to HTML | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 165 ms | 218 ms | 127 ms | 144 MB | 149 MB | 9 |
| PDF to Markdown | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 93.4% | 521 ms | 671 ms | 1.1 s | 122 MB | 132 MB | 3 |
| PDF to Markdown | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 116 ms | 166 ms | 102 ms | 138 MB | 140 MB | 12 |
| PDF to text | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 92.0% | 535 ms | 628 ms | 1.1 s | 122 MB | 130 MB | 3 |
| PDF to text | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 116 ms | 167 ms | 101 ms | 138 MB | 140 MB | 12 |
| PDF to EPUB | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 93.1% | 619 ms | 721 ms | 1.4 s | 132 MB | 144 MB | 2 |
| PDF to EPUB | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 166 ms | 218 ms | 125 ms | 148 MB | 152 MB | 9 |
| PDF to SVG | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 9.2% | 365 ms | 468 ms | 609 ms | 104 MB | 122 MB | 4 |
| PDF to SVG | LibreOffice | 101 | 99.0% | 99.0% | 1.0% | 0.0% | 94.5% | 169 ms | 220 ms | 129 ms | 138 MB | 142 MB | 8 |
| PDF to PDF/A-2b | Office Convert | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 99.9% | 418 ms | 518 ms | 892 ms | 112 MB | 128 MB | 3 |
| PDF to PDF/A-2b | LibreOffice | 101 | 100.0% | 100.0% | 0.0% | 0.0% | 95.1% | 169 ms | 174 ms | 126 ms | 138 MB | 141 MB | 8 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.83 | 0.82 | 0.92 | 0.95 | 0.89 | 1.00 | – | – |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.35 | 0.70 | 0.81 | 0.93 | 0.77 | 1.00 | – | – |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.82 | 0.65 | 0.92 | 0.93 | 0.90 | 1.00 | – | – |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.74 | 0.84 | 0.94 | 0.96 | 0.89 | 1.00 | – | – |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.92 | 0.92 | 0.87 | – | – | – |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.93 | 0.94 | 0.88 | – | – | – |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to text | Office Convert | 30 | – | – | – | 0.94 | 0.94 | 0.89 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.92 | 0.80 | 0.87 | – | – | – |
| PDF to EPUB | LibreOffice | 30 | 1.00 | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to SVG | Office Convert | 30 | – | 0.69 | – | – | – | – | 1.00 | – | – |
| PDF to SVG | LibreOffice | 29 | – | 0.56 | – | – | – | – | 0.84 | – | – |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 0.95 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | – | – |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.78 | 0.84 | 0.94 | 0.96 | 0.89 | 1.00 | – | – |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 101 files both converted: Office Convert keeps 93.8% of the text, LibreOffice 94.6%. Office Convert better on 11, LibreOffice better on 21, level on 69.

## PDF to PowerPoint (PPTX)

**Head to head** on 101 files both converted: Office Convert keeps 93.7% of the text, LibreOffice 94.5%. Office Convert better on 9, LibreOffice better on 21, level on 71.

## PDF to HTML

**Head to head** on 101 files both converted: Office Convert keeps 92.9% of the text, LibreOffice 0.0%. Office Convert better on 101, LibreOffice better on 0, level on 0.

## PDF to Markdown

**Head to head** on 101 files both converted: Office Convert keeps 93.4% of the text, LibreOffice 0.0%. Office Convert better on 101, LibreOffice better on 0, level on 0.

## PDF to text

**Head to head** on 101 files both converted: Office Convert keeps 92.0% of the text, LibreOffice 0.0%. Office Convert better on 101, LibreOffice better on 0, level on 0.

## PDF to EPUB

**Head to head** on 101 files both converted: Office Convert keeps 93.1% of the text, LibreOffice 0.0%. Office Convert better on 101, LibreOffice better on 0, level on 0.

## PDF to SVG

**Head to head** on 100 files both converted: Office Convert keeps 9.2% of the text, LibreOffice 94.5%. Office Convert better on 0, LibreOffice better on 100, level on 0.

## PDF to PDF/A-2b

**Head to head** on 101 files both converted: Office Convert keeps 99.9% of the text, LibreOffice 95.1%. Office Convert better on 62, LibreOffice better on 0, level on 39.
