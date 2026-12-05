# pdfjs

[All results](README.md) · machine `m5pro`

**Source:** Mozilla pdf.js test suite (github.com/mozilla/pdf.js test/pdfs)  
**Files:** 1015  
**File names:** published  
**To investigate:** [280 files](issues/pdfjs.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 1015 | 98.5% | 98.1% | 1.5% | 0.0% | 87.1% | 466 ms | 820 ms | 871 ms | 112 MB | 188 MB | 4 |
| PDF to Word (DOCX) | LibreOffice | 1015 | 97.4% | 97.4% | 1.4% | 1.2% | 93.5% | 166 ms | 524 ms | 127 ms | 142 MB | 163 MB | 1 |
| PDF to PowerPoint (PPTX) | Office Convert | 1015 | 98.5% | 97.8% | 1.5% | 0.0% | 90.1% | 465 ms | 875 ms | 838 ms | 112 MB | 195 MB | 4 |
| PDF to PowerPoint (PPTX) | LibreOffice | 1015 | 98.2% | 98.2% | 1.5% | 0.3% | 93.2% | 166 ms | 499 ms | 124 ms | 137 MB | 159 MB | 4 |
| PDF to HTML | Office Convert | 1015 | 98.5% | 98.1% | 1.5% | 0.0% | 87.5% | 465 ms | 824 ms | 854 ms | 112 MB | 187 MB | 4 |
| PDF to HTML | LibreOffice | 1015 | 97.3% | 97.3% | 1.5% | 1.2% | 0.0% | 125 ms | 536 ms | 116 ms | 141 MB | 162 MB | 2 |
| PDF to Markdown | Office Convert | 1015 | 98.5% | 98.1% | 1.5% | 0.0% | 87.6% | 466 ms | 821 ms | 852 ms | 111 MB | 191 MB | 4 |
| PDF to Markdown | LibreOffice | 1015 | 97.3% | 97.3% | 1.4% | 1.3% | 0.0% | 119 ms | 372 ms | 109 ms | 137 MB | 147 MB | 2 |
| PDF to text | Office Convert | 1015 | 98.5% | 98.4% | 1.5% | 0.0% | 80.5% | 422 ms | 719 ms | 843 ms | 110 MB | 154 MB | 4 |
| PDF to text | LibreOffice | 1015 | 97.3% | 97.3% | 1.4% | 1.3% | 0.0% | 125 ms | 319 ms | 116 ms | 137 MB | 147 MB | 2 |
| PDF to EPUB | Office Convert | 1015 | 98.5% | 98.1% | 1.5% | 0.0% | 87.5% | 517 ms | 923 ms | 983 ms | 122 MB | 198 MB | 3 |
| PDF to EPUB | LibreOffice | 1015 | 97.0% | 97.0% | 1.5% | 1.5% | 0.1% | 167 ms | 423 ms | 135 ms | 144 MB | 164 MB | 1 |
| PDF to SVG | Office Convert | 1015 | 98.4% | 98.4% | 1.6% | 0.0% | 66.9% | 275 ms | 516 ms | 441 ms | 98 MB | 133 MB | 6 |
| PDF to SVG | LibreOffice | 1015 | 94.8% | 94.8% | 4.3% | 0.9% | 95.0% | 167 ms | 419 ms | 138 ms | 135 MB | 160 MB | 1 |
| PDF to PDF/A-2b | Office Convert | 1015 | 98.3% | 98.3% | 1.7% | 0.0% | 99.6% | 320 ms | 546 ms | 549 ms | 103 MB | 137 MB | 5 |
| PDF to PDF/A-2b | LibreOffice | 1015 | 98.0% | 98.0% | 1.5% | 0.5% | 92.3% | 167 ms | 574 ms | 131 ms | 135 MB | 160 MB | 4 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.66 | 0.53 | 0.79 | 0.80 | 0.73 | 0.98 | 0.78 | – |
| PDF to Word (DOCX) | LibreOffice | 29 | 1.00 | 0.34 | 0.38 | 0.45 | 0.99 | 0.39 | 1.00 | 1.00 | – |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.67 | 0.51 | 0.79 | 0.79 | 0.68 | 1.00 | 0.79 | – |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.72 | 0.78 | 0.99 | 0.86 | 0.67 | 1.00 | 0.93 | – |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.79 | 0.78 | 0.73 | – | 0.78 | – |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | – |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.77 | 0.80 | 0.64 | – | 0.78 | – |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | – |
| PDF to text | Office Convert | 30 | – | – | – | 0.80 | 0.80 | 0.73 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.79 | 0.76 | 0.73 | – | 0.78 | – |
| PDF to EPUB | LibreOffice | 30 | 1.00 | – | – | 0.00 | 0.40 | 0.00 | – | 0.00 | – |
| PDF to SVG | Office Convert | 30 | – | 0.74 | – | – | – | – | 1.00 | 0.88 | – |
| PDF to SVG | LibreOffice | 29 | – | 0.68 | – | – | – | – | 0.90 | 0.87 | – |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 0.92 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | – |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.84 | 0.81 | 0.81 | 0.84 | 0.73 | 1.00 | 0.99 | – |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 122 files both converted: Office Convert keeps 87.2% of the text, LibreOffice 93.5%. Office Convert better on 7, LibreOffice better on 31, level on 84.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/issue19802.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/issue16316.pdf` | LibreOffice | 0% | 100% |
| `repo/test/pdfs/bug1978317.pdf` | LibreOffice | 98% | 0% |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | LibreOffice | 7% | 100% |
| `repo/test/pdfs/issue7454.pdf` | LibreOffice | 8% | 100% |
| `repo/test/pdfs/issue12295.pdf` | LibreOffice | 84% | 0% |
| `repo/test/pdfs/bug946506.pdf` | LibreOffice | 0% | 78% |
| `repo/test/pdfs/issue1350.pdf` | LibreOffice | 33% | 100% |
| `repo/test/pdfs/issue2948.pdf` | LibreOffice | 61% | 0% |
| `repo/test/pdfs/standard_fonts.pdf` | LibreOffice | 47% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/bug946506.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue269_2.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue16316.pdf` | ok | 0% |  |
| `repo/test/pdfs/poppler-90-0-fuzzed.pdf` | ok | 6% |  |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | ok | 7% |  |
| `repo/test/pdfs/issue7454.pdf` | ok | 8% |  |
| `repo/test/pdfs/issue19800.pdf` | ok | 20% |  |
| `repo/test/pdfs/issue14497.pdf` | ok | 22% |  |
| `repo/test/pdfs/issue1350.pdf` | ok | 33% |  |
| `repo/test/pdfs/issue20232.pdf` | ok | 42% |  |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 124 files both converted: Office Convert keeps 90.0% of the text, LibreOffice 93.2%. Office Convert better on 8, LibreOffice better on 22, level on 94.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/issue19802.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/issue16316.pdf` | LibreOffice | 0% | 100% |
| `repo/test/pdfs/bug1978317.pdf` | LibreOffice | 98% | 0% |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | LibreOffice | 7% | 100% |
| `repo/test/pdfs/issue7454.pdf` | LibreOffice | 8% | 100% |
| `repo/test/pdfs/ThuluthFeatures.pdf` | LibreOffice | 92% | 0% |
| `repo/test/pdfs/issue14497.pdf` | LibreOffice | 97% | 17% |
| `repo/test/pdfs/issue1350.pdf` | LibreOffice | 33% | 100% |
| `repo/test/pdfs/ShowText-ShadingPattern.pdf` | LibreOffice | 43% | 100% |
| `repo/test/pdfs/bug946506.pdf` | LibreOffice | 26% | 78% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/issue269_2.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue16316.pdf` | ok | 0% |  |
| `repo/test/pdfs/poppler-90-0-fuzzed.pdf` | ok | 6% |  |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | ok | 7% |  |
| `repo/test/pdfs/issue7454.pdf` | ok | 8% |  |
| `repo/test/pdfs/issue20232.pdf` | ok | 13% |  |
| `repo/test/pdfs/issue19800.pdf` | ok | 20% |  |
| `repo/test/pdfs/bug946506.pdf` | ok | 26% |  |
| `repo/test/pdfs/issue1350.pdf` | ok | 33% |  |
| `repo/test/pdfs/ShowText-ShadingPattern.pdf` | ok | 43% |  |

</details>

## PDF to HTML

**Head to head** on 122 files both converted: Office Convert keeps 87.5% of the text, LibreOffice 0.0%. Office Convert better on 119, LibreOffice better on 0, level on 3.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/xfa_issue14315.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/xfa_filled_imm1344e.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/signed_verified.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/rotation.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/radial_gradients.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/quadpoints.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr4922.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr12828.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdkids.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdfjs_wikipedia.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/bug946506.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue269_2.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue16316.pdf` | ok | 0% |  |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | ok | 6% |  |
| `repo/test/pdfs/poppler-90-0-fuzzed.pdf` | ok | 6% |  |
| `repo/test/pdfs/issue7454.pdf` | ok | 8% |  |
| `repo/test/pdfs/issue19800.pdf` | ok | 20% |  |
| `repo/test/pdfs/issue14497.pdf` | ok | 22% |  |
| `repo/test/pdfs/issue1350.pdf` | ok | 33% |  |
| `repo/test/pdfs/standard_fonts.pdf` | ok | 47% |  |

</details>

## PDF to Markdown

**Head to head** on 121 files both converted: Office Convert keeps 87.5% of the text, LibreOffice 0.0%. Office Convert better on 120, LibreOffice better on 0, level on 1.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/xfa_issue14315.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/xfa_filled_imm1344e.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/signed_verified.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/rotation.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/radial_gradients.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/quadpoints.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr4922.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr12828.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdkids.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdfjs_wikipedia.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/issue16316.pdf` | ok | 0% |  |
| `repo/test/pdfs/bug946506.pdf` | ok | 2% |  |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | ok | 6% |  |
| `repo/test/pdfs/poppler-90-0-fuzzed.pdf` | ok | 6% |  |
| `repo/test/pdfs/issue7454.pdf` | ok | 8% |  |
| `repo/test/pdfs/issue269_2.pdf` | ok | 10% |  |
| `repo/test/pdfs/issue19800.pdf` | ok | 20% |  |
| `repo/test/pdfs/issue14497.pdf` | ok | 22% |  |
| `repo/test/pdfs/issue1350.pdf` | ok | 34% |  |
| `repo/test/pdfs/issue16538.pdf` | ok | 43% |  |

</details>

## PDF to text

**Head to head** on 122 files both converted: Office Convert keeps 80.2% of the text, LibreOffice 0.0%. Office Convert better on 119, LibreOffice better on 0, level on 3.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/xfa_issue14315.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/xfa_filled_imm1344e.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/signed_verified.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/rotation.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/radial_gradients.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/quadpoints.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr4922.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr12828.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr12564.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdkids.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/issue269_2.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue16316.pdf` | ok | 0% |  |
| `repo/test/pdfs/bug946506.pdf` | ok | 1% |  |
| `repo/test/pdfs/issue7454.pdf` | ok | 4% |  |
| `repo/test/pdfs/poppler-90-0-fuzzed.pdf` | ok | 6% |  |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | ok | 6% |  |
| `regress/issue10175.pdf` | ok | 13% |  |
| `repo/test/pdfs/issue10175.pdf` | ok | 13% |  |
| `repo/test/pdfs/issue19800.pdf` | ok | 20% |  |
| `repo/test/pdfs/bug1992868.pdf` | ok | 20% |  |

</details>

## PDF to EPUB

**Head to head** on 119 files both converted: Office Convert keeps 87.3% of the text, LibreOffice 0.1%. Office Convert better on 116, LibreOffice better on 0, level on 3.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/xfa_issue14315.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/xfa_filled_imm1344e.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/signed_verified.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/rotation.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/radial_gradients.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/quadpoints.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr4922.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pr12828.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdkids.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/pdfjs_wikipedia.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/bug946506.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue269_2.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue16316.pdf` | ok | 0% |  |
| `repo/test/pdfs/XiaoBiaoSong.pdf` | ok | 6% |  |
| `repo/test/pdfs/poppler-90-0-fuzzed.pdf` | ok | 6% |  |
| `repo/test/pdfs/issue7454.pdf` | ok | 8% |  |
| `repo/test/pdfs/issue19800.pdf` | ok | 20% |  |
| `repo/test/pdfs/issue14497.pdf` | ok | 22% |  |
| `repo/test/pdfs/issue1350.pdf` | ok | 34% |  |
| `repo/test/pdfs/issue20232.pdf` | ok | 47% |  |

</details>

## PDF to SVG

**Head to head** on 116 files both converted: Office Convert keeps 67.1% of the text, LibreOffice 95.0%. Office Convert better on 3, LibreOffice better on 72, level on 41.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/pr4922.pdf` | LibreOffice | 0% | 100% |
| `repo/test/pdfs/issue6605.pdf` | LibreOffice | 0% | 100% |
| `repo/test/pdfs/issue16263.pdf` | LibreOffice | 0% | 100% |
| `repo/test/pdfs/issue19802.pdf` | LibreOffice | 99% | 0% |
| `repo/test/pdfs/issue11656.pdf` | LibreOffice | 0% | 96% |
| `repo/test/pdfs/issue6127.pdf` | LibreOffice | 96% | 0% |
| `repo/test/pdfs/bug886717.pdf` | LibreOffice | 6% | 100% |
| `repo/test/pdfs/tracemonkey_with_editable_annotations.pdf` | LibreOffice | 6% | 99% |
| `repo/test/pdfs/tracemonkey_with_annotations.pdf` | LibreOffice | 6% | 99% |
| `repo/test/pdfs/tracemonkey_freetext.pdf` | LibreOffice | 6% | 99% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `repo/test/pdfs/issue11656.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue16263.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue269_2.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue6605.pdf` | ok | 0% |  |
| `repo/test/pdfs/issue918.pdf` | ok | 0% |  |
| `repo/test/pdfs/pr4922.pdf` | ok | 0% |  |
| `repo/test/pdfs/bug1992868.pdf` | ok | 6% |  |
| `repo/test/pdfs/comments.pdf` | ok | 6% |  |
| `repo/test/pdfs/highlights.pdf` | ok | 6% |  |
| `repo/test/pdfs/issue12337.pdf` | ok | 6% |  |

</details>

## PDF to PDF/A-2b

**Head to head** on 123 files both converted: Office Convert keeps 99.6% of the text, LibreOffice 93.0%. Office Convert better on 25, LibreOffice better on 0, level on 98.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `repo/test/pdfs/issue269_2.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/issue19802.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/bug1978317.pdf` | LibreOffice | 100% | 0% |
| `repo/test/pdfs/issue5747.pdf` | LibreOffice | 100% | 2% |
| `repo/test/pdfs/issue19800.pdf` | LibreOffice | 100% | 7% |
| `repo/test/pdfs/issue7454.pdf` | LibreOffice | 100% | 8% |
| `repo/test/pdfs/issue1350.pdf` | LibreOffice | 100% | 33% |
| `repo/test/pdfs/ThuluthFeatures.pdf` | LibreOffice | 64% | 0% |
| `repo/test/pdfs/TAMReview.pdf` | LibreOffice | 100% | 60% |
| `repo/test/pdfs/issue20232.pdf` | LibreOffice | 100% | 63% |

</details>
