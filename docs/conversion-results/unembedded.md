# unembedded

[All results](README.md) · machine `m5pro`

**Source:** Generated PDFs with unembedded fonts  
**Files:** 98  
**File names:** published  
**To investigate:** [139 files](issues/unembedded.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 94.7% | 524 ms | 670 ms | 1.1 s | 123 MB | 134 MB | 3 |
| PDF to Word (DOCX) | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 95.1% | 168 ms | 216 ms | 134 ms | 145 MB | 148 MB | 8 |
| PDF to PowerPoint (PPTX) | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 94.7% | 624 ms | 979 ms | 1.3 s | 122 MB | 134 MB | 2 |
| PDF to PowerPoint (PPTX) | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 95.0% | 168 ms | 219 ms | 141 ms | 139 MB | 142 MB | 8 |
| PDF to HTML | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 93.8% | 723 ms | 977 ms | 1.5 s | 122 MB | 132 MB | 2 |
| PDF to HTML | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 167 ms | 220 ms | 146 ms | 144 MB | 149 MB | 8 |
| PDF to Markdown | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 94.4% | 617 ms | 819 ms | 1.2 s | 121 MB | 130 MB | 2 |
| PDF to Markdown | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 120 ms | 171 ms | 117 ms | 138 MB | 140 MB | 10 |
| PDF to text | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 92.9% | 565 ms | 670 ms | 1.1 s | 122 MB | 131 MB | 3 |
| PDF to text | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 116 ms | 168 ms | 105 ms | 138 MB | 140 MB | 11 |
| PDF to EPUB | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 94.0% | 673 ms | 823 ms | 1.4 s | 131 MB | 143 MB | 2 |
| PDF to EPUB | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 165 ms | 217 ms | 125 ms | 148 MB | 152 MB | 9 |
| PDF to SVG | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 8.2% | 366 ms | 467 ms | 611 ms | 102 MB | 120 MB | 4 |
| PDF to SVG | LibreOffice | 98 | 99.0% | 99.0% | 1.0% | 0.0% | 95.0% | 117 ms | 171 ms | 114 ms | 138 MB | 142 MB | 10 |
| PDF to PDF/A-2b | Office Convert | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 99.9% | 416 ms | 477 ms | 872 ms | 112 MB | 130 MB | 3 |
| PDF to PDF/A-2b | LibreOffice | 98 | 100.0% | 100.0% | 0.0% | 0.0% | 95.4% | 116 ms | 170 ms | 112 ms | 138 MB | 141 MB | 11 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.81 | 0.82 | 0.92 | 0.95 | 0.90 | 1.00 | – | – |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.38 | 0.69 | 0.77 | 0.92 | 0.75 | 1.00 | – | – |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.82 | 0.66 | 0.93 | 0.94 | 0.90 | 1.00 | – | – |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.73 | 0.86 | 0.93 | 0.96 | 0.89 | 1.00 | – | – |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.92 | 0.93 | 0.86 | – | – | – |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.93 | 0.94 | 0.87 | – | – | – |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to text | Office Convert | 30 | – | – | – | 0.94 | 0.94 | 0.88 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.93 | 0.81 | 0.86 | – | – | – |
| PDF to EPUB | LibreOffice | 30 | 1.00 | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to SVG | Office Convert | 30 | – | 0.65 | – | – | – | – | 1.00 | – | – |
| PDF to SVG | LibreOffice | 30 | – | 0.58 | – | – | – | – | 0.84 | – | – |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 0.94 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | – | – |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.79 | 0.85 | 0.93 | 0.97 | 0.90 | 1.00 | – | – |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 98 files both converted: Office Convert keeps 94.7% of the text, LibreOffice 95.1%. Office Convert better on 11, LibreOffice better on 18, level on 69.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `e-dvipdfmx-stripped/ligatures.pdf` | LibreOffice | 100% | 54% |
| `d-pk-type3/ligatures.pdf` | LibreOffice | 100% | 54% |
| `b-noembed-ot1/ligatures.pdf` | LibreOffice | 52% | 80% |
| `b-noembed-ot1/accents.pdf` | LibreOffice | 49% | 74% |
| `e-dvipdfmx-stripped/accents.pdf` | LibreOffice | 49% | 73% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `b-noembed-ot1/accents.pdf` | ok | 49% |  |
| `e-dvipdfmx-stripped/accents.pdf` | ok | 49% |  |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 98 files both converted: Office Convert keeps 94.7% of the text, LibreOffice 95.0%. Office Convert better on 9, LibreOffice better on 18, level on 71.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `e-dvipdfmx-stripped/ligatures.pdf` | LibreOffice | 100% | 53% |
| `d-pk-type3/ligatures.pdf` | LibreOffice | 100% | 53% |
| `b-noembed-ot1/ligatures.pdf` | LibreOffice | 52% | 80% |
| `b-noembed-ot1/accents.pdf` | LibreOffice | 49% | 74% |
| `e-dvipdfmx-stripped/accents.pdf` | LibreOffice | 49% | 73% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `b-noembed-ot1/accents.pdf` | ok | 49% |  |
| `e-dvipdfmx-stripped/accents.pdf` | ok | 49% |  |

</details>

## PDF to HTML

**Head to head** on 98 files both converted: Office Convert keeps 93.8% of the text, LibreOffice 0.0%. Office Convert better on 98, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `g-noembed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-noembed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/ligatures.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/ligatures.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/beamer-slide.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `b-noembed-ot1/accents.pdf` | ok | 49% |  |
| `e-dvipdfmx-stripped/accents.pdf` | ok | 49% |  |

</details>

## PDF to Markdown

**Head to head** on 98 files both converted: Office Convert keeps 94.4% of the text, LibreOffice 0.0%. Office Convert better on 98, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `g-noembed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-noembed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/accents.pdf` | LibreOffice | 100% | 0% |
| `f-lualatex-stripped/table-report.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `b-noembed-ot1/accents.pdf` | ok | 49% |  |
| `e-dvipdfmx-stripped/accents.pdf` | ok | 49% |  |

</details>

## PDF to text

**Head to head** on 98 files both converted: Office Convert keeps 92.9% of the text, LibreOffice 0.0%. Office Convert better on 98, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `g-noembed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-noembed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/accents.pdf` | LibreOffice | 100% | 0% |
| `f-lualatex-stripped/table-report.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `b-noembed-ot1/accents.pdf` | ok | 49% |  |
| `e-dvipdfmx-stripped/accents.pdf` | ok | 49% |  |

</details>

## PDF to EPUB

**Head to head** on 98 files both converted: Office Convert keeps 94.0% of the text, LibreOffice 0.0%. Office Convert better on 98, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `g-noembed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-noembed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/table-report.pdf` | LibreOffice | 100% | 0% |
| `g-embed-ptm/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/ligatures.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-stripped/beamer-slide.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/table-report.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/ligatures.pdf` | LibreOffice | 100% | 0% |
| `f-xelatex-embed/beamer-slide.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `b-noembed-ot1/accents.pdf` | ok | 49% |  |
| `e-dvipdfmx-stripped/accents.pdf` | ok | 49% |  |

</details>

## PDF to SVG

**Head to head** on 97 files both converted: Office Convert keeps 8.2% of the text, LibreOffice 95.0%. Office Convert better on 0, LibreOffice better on 97, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `g-noembed-ptm/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `g-embed-ptm/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `f-lualatex-embed/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `c-noembed-t1/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `c-noembed-lm/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `c-embed-t1/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `c-embed-lm/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `a-embed-ot1/beamer-slide.pdf` | LibreOffice | 1% | 100% |
| `d-pk-type3/table-report.pdf` | LibreOffice | 0% | 98% |
| `d-pk-type3/twocol.pdf` | LibreOffice | 0% | 98% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `d-pk-type3/accents.pdf` | ok | 0% |  |
| `d-pk-type3/article-math.pdf` | ok | 0% |  |
| `d-pk-type3/beamer-slide.pdf` | ok | 0% |  |
| `d-pk-type3/biblio.pdf` | ok | 0% |  |
| `d-pk-type3/ligatures.pdf` | ok | 0% |  |
| `d-pk-type3/table-report.pdf` | ok | 0% |  |
| `d-pk-type3/twocol.pdf` | ok | 0% |  |
| `a-embed-ot1/accents.pdf` | ok | 1% |  |
| `a-embed-ot1/beamer-slide.pdf` | ok | 1% |  |
| `b-noembed-ot1/beamer-slide.pdf` | ok | 1% |  |

</details>

## PDF to PDF/A-2b

**Head to head** on 98 files both converted: Office Convert keeps 99.9% of the text, LibreOffice 95.4%. Office Convert better on 59, LibreOffice better on 0, level on 39.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `d-pk-type3/accents.pdf` | LibreOffice | 100% | 63% |
| `a-embed-ot1/accents.pdf` | LibreOffice | 100% | 70% |
| `e-dvipdfmx-stripped/accents.pdf` | LibreOffice | 100% | 73% |
| `b-noembed-ot1/accents.pdf` | LibreOffice | 100% | 73% |
| `d-pk-type3/ligatures.pdf` | LibreOffice | 100% | 76% |
| `b-noembed-ot1/ligatures.pdf` | LibreOffice | 100% | 80% |

</details>
