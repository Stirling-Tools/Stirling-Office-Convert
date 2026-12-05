# own-pdf

[All results](README.md) · machine `m5pro`

**Source:** Office Convert's own generated bench PDFs (Word, LibreOffice, LaTeX, Chrome)  
**Files:** 124  
**File names:** published  
**To investigate:** [61 files](issues/own-pdf.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.9% | 574 ms | 875 ms | 1.3 s | 126 MB | 171 MB | 4 |
| PDF to Word (DOCX) | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.8% | 169 ms | 767 ms | 168 ms | 149 MB | 193 MB | 9 |
| PDF to PowerPoint (PPTX) | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 99.3% | 628 ms | 1.0 s | 1.4 s | 133 MB | 195 MB | 4 |
| PDF to PowerPoint (PPTX) | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.7% | 168 ms | 419 ms | 163 ms | 141 MB | 166 MB | 12 |
| PDF to HTML | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.8% | 620 ms | 871 ms | 1.3 s | 126 MB | 178 MB | 4 |
| PDF to HTML | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 217 ms | 819 ms | 203 ms | 150 MB | 177 MB | 8 |
| PDF to Markdown | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.8% | 621 ms | 831 ms | 1.3 s | 125 MB | 173 MB | 4 |
| PDF to Markdown | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 166 ms | 469 ms | 138 ms | 141 MB | 164 MB | 12 |
| PDF to text | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.6% | 571 ms | 823 ms | 1.2 s | 123 MB | 166 MB | 4 |
| PDF to text | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 165 ms | 518 ms | 137 ms | 141 MB | 164 MB | 12 |
| PDF to EPUB | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 98.9% | 721 ms | 939 ms | 1.6 s | 138 MB | 186 MB | 4 |
| PDF to EPUB | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 215 ms | 920 ms | 178 ms | 154 MB | 225 MB | 9 |
| PDF to SVG | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 80.9% | 369 ms | 570 ms | 743 ms | 120 MB | 181 MB | 7 |
| PDF to SVG | LibreOffice | 124 | 99.2% | 99.2% | 0.8% | 0.0% | 98.7% | 167 ms | 469 ms | 159 ms | 141 MB | 168 MB | 11 |
| PDF to PDF/A-2b | Office Convert | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 100.0% | 415 ms | 518 ms | 730 ms | 109 MB | 125 MB | 6 |
| PDF to PDF/A-2b | LibreOffice | 124 | 100.0% | 100.0% | 0.0% | 0.0% | 99.3% | 167 ms | 367 ms | 153 ms | 141 MB | 164 MB | 12 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.77 | 0.78 | 0.99 | 1.00 | 0.96 | 0.96 | 0.90 | 0.63 |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.48 | 0.79 | 0.88 | 0.97 | 0.84 | 1.00 | 0.83 | 0.00 |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.83 | 0.73 | 0.99 | 0.99 | 0.94 | 1.00 | 0.83 | 0.63 |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.75 | 0.89 | 0.96 | 0.97 | 0.94 | 1.00 | 0.83 | 0.00 |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.98 | 0.98 | 0.84 | – | 0.90 | 0.63 |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.98 | 0.00 |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.98 | 0.99 | 0.85 | – | 0.90 | 0.63 |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to text | Office Convert | 30 | – | – | – | 0.99 | 0.99 | 0.86 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.98 | 0.88 | 0.84 | – | 0.93 | 0.63 |
| PDF to EPUB | LibreOffice | 30 | 1.00 | – | – | 0.00 | 0.03 | 0.00 | – | 0.00 | 0.00 |
| PDF to SVG | Office Convert | 30 | – | 0.77 | – | – | – | – | 1.00 | 0.90 | 0.63 |
| PDF to SVG | LibreOffice | 29 | – | 0.40 | – | – | – | – | 0.66 | 0.83 | 0.63 |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.91 | 0.93 | 0.99 | 0.99 | 0.95 | 1.00 | 0.93 | 0.00 |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 118 files both converted: Office Convert keeps 98.9% of the text, LibreOffice 98.8%. Office Convert better on 4, LibreOffice better on 9, level on 105.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `real/tabula_arabic.pdf` | LibreOffice | 100% | 4% |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 118 files both converted: Office Convert keeps 99.3% of the text, LibreOffice 98.7%. Office Convert better on 4, LibreOffice better on 3, level on 111.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `real/tabula_arabic.pdf` | LibreOffice | 100% | 4% |

</details>

## PDF to HTML

**Head to head** on 118 files both converted: Office Convert keeps 98.8% of the text, LibreOffice 0.0%. Office Convert better on 118, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `word/d33_press_release.pdf` | LibreOffice | 100% | 0% |
| `word/d32_poems.pdf` | LibreOffice | 100% | 0% |
| `word/d31_schedule_landscape.pdf` | LibreOffice | 100% | 0% |
| `word/d30_faq_links.pdf` | LibreOffice | 100% | 0% |
| `word/d28_financial_statement.pdf` | LibreOffice | 100% | 0% |
| `word/d26_alignment_indents.pdf` | LibreOffice | 100% | 0% |
| `word/d25_brochure.pdf` | LibreOffice | 100% | 0% |
| `word/d24_charts.pdf` | LibreOffice | 100% | 0% |
| `word/d22_meeting_minutes.pdf` | LibreOffice | 100% | 0% |
| `word/d21_form.pdf` | LibreOffice | 100% | 0% |

</details>

## PDF to Markdown

**Head to head** on 118 files both converted: Office Convert keeps 98.8% of the text, LibreOffice 0.0%. Office Convert better on 118, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `word/d33_press_release.pdf` | LibreOffice | 100% | 0% |
| `word/d32_poems.pdf` | LibreOffice | 100% | 0% |
| `word/d31_schedule_landscape.pdf` | LibreOffice | 100% | 0% |
| `word/d30_faq_links.pdf` | LibreOffice | 100% | 0% |
| `word/d28_financial_statement.pdf` | LibreOffice | 100% | 0% |
| `word/d26_alignment_indents.pdf` | LibreOffice | 100% | 0% |
| `word/d25_brochure.pdf` | LibreOffice | 100% | 0% |
| `word/d24_charts.pdf` | LibreOffice | 100% | 0% |
| `word/d22_meeting_minutes.pdf` | LibreOffice | 100% | 0% |
| `word/d21_form.pdf` | LibreOffice | 100% | 0% |

</details>

## PDF to text

**Head to head** on 118 files both converted: Office Convert keeps 98.6% of the text, LibreOffice 0.0%. Office Convert better on 118, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `word/d33_press_release.pdf` | LibreOffice | 100% | 0% |
| `word/d32_poems.pdf` | LibreOffice | 100% | 0% |
| `word/d31_schedule_landscape.pdf` | LibreOffice | 100% | 0% |
| `word/d30_faq_links.pdf` | LibreOffice | 100% | 0% |
| `word/d28_financial_statement.pdf` | LibreOffice | 100% | 0% |
| `word/d26_alignment_indents.pdf` | LibreOffice | 100% | 0% |
| `word/d25_brochure.pdf` | LibreOffice | 100% | 0% |
| `word/d24_charts.pdf` | LibreOffice | 100% | 0% |
| `word/d22_meeting_minutes.pdf` | LibreOffice | 100% | 0% |
| `word/d21_form.pdf` | LibreOffice | 100% | 0% |

</details>

## PDF to EPUB

**Head to head** on 118 files both converted: Office Convert keeps 98.9% of the text, LibreOffice 0.0%. Office Convert better on 118, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `word/d33_press_release.pdf` | LibreOffice | 100% | 0% |
| `word/d32_poems.pdf` | LibreOffice | 100% | 0% |
| `word/d31_schedule_landscape.pdf` | LibreOffice | 100% | 0% |
| `word/d30_faq_links.pdf` | LibreOffice | 100% | 0% |
| `word/d28_financial_statement.pdf` | LibreOffice | 100% | 0% |
| `word/d26_alignment_indents.pdf` | LibreOffice | 100% | 0% |
| `word/d25_brochure.pdf` | LibreOffice | 100% | 0% |
| `word/d24_charts.pdf` | LibreOffice | 100% | 0% |
| `word/d22_meeting_minutes.pdf` | LibreOffice | 100% | 0% |
| `word/d19_developer_guide.pdf` | LibreOffice | 100% | 0% |

</details>

## PDF to SVG

**Head to head** on 117 files both converted: Office Convert keeps 80.7% of the text, LibreOffice 98.7%. Office Convert better on 1, LibreOffice better on 59, level on 57.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `real/tabula_MultiColumn.pdf` | LibreOffice | 0% | 100% |
| `src/latex/tex02_report_hyphenated/tex02_report_hyphenated.pdf` | LibreOffice | 1% | 100% |
| `latex/tex02_report_hyphenated.pdf` | LibreOffice | 1% | 100% |
| `real/stirling_crop_test.pdf` | LibreOffice | 0% | 98% |
| `real/tabula_offense.pdf` | LibreOffice | 97% | 0% |
| `src/latex/tex01_paper_twocol/tex01_paper_twocol.pdf` | LibreOffice | 3% | 100% |
| `latex/tex01_paper_twocol.pdf` | LibreOffice | 3% | 100% |
| `real/tabula_mednine.pdf` | LibreOffice | 1% | 98% |
| `src/latex/tex03_math_notes/tex03_math_notes.pdf` | LibreOffice | 5% | 98% |
| `latex/tex03_math_notes.pdf` | LibreOffice | 5% | 98% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `real/stirling_crop_test.pdf` | ok | 0% |  |
| `real/tabula_MultiColumn.pdf` | ok | 0% |  |
| `real/tabula_mednine.pdf` | ok | 1% |  |
| `latex/tex02_report_hyphenated.pdf` | ok | 1% |  |
| `src/latex/tex02_report_hyphenated/tex02_report_hyphenated.pdf` | ok | 1% |  |
| `latex/tex01_paper_twocol.pdf` | ok | 3% |  |
| `src/latex/tex01_paper_twocol/tex01_paper_twocol.pdf` | ok | 3% |  |
| `latex/tex03_math_notes.pdf` | ok | 5% |  |
| `src/latex/tex03_math_notes/tex03_math_notes.pdf` | ok | 5% |  |
| `real/tabula_rotated_page.pdf` | ok | 20% |  |

</details>

## PDF to PDF/A-2b

**Head to head** on 118 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 99.3%. Office Convert better on 10, LibreOffice better on 0, level on 108.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `real/tabula_arabic.pdf` | LibreOffice | 100% | 67% |

</details>
