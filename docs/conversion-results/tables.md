# tables

[All results](README.md) · machine `m5pro`

**Source:** Generated spreadsheets rendered to PDF  
**Files:** 845  
**File names:** published  
**To investigate:** [1250 files](issues/tables.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 89.9% | 678 ms | 1.2 s | 1.6 s | 134 MB | 207 MB | 8 |
| PDF to Word (DOCX) | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 98.8% | 317 ms | 2.9 s | 302 ms | 159 MB | 262 MB | 4 |
| PDF to PowerPoint (PPTX) | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 90.5% | 825 ms | 1.7 s | 2.0 s | 166 MB | 250 MB | 7 |
| PDF to PowerPoint (PPTX) | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 98.8% | 267 ms | 1.1 s | 249 ms | 147 MB | 200 MB | 13 |
| PDF to Excel (XLSX) | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 68.7% | 569 ms | 1.0 s | 1.2 s | 122 MB | 188 MB | 9 |
| PDF to Excel (XLSX) | LibreOffice | 845 | not supported | | | | | | | | | | |
| PDF to CSV | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 64.1% | 519 ms | 933 ms | 1.2 s | 121 MB | 187 MB | 10 |
| PDF to CSV | LibreOffice | 845 | not supported | | | | | | | | | | |
| PDF to HTML | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 91.0% | 667 ms | 1.1 s | 1.5 s | 135 MB | 215 MB | 8 |
| PDF to HTML | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 371 ms | 2.8 s | 367 ms | 154 MB | 210 MB | 4 |
| PDF to Markdown | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 94.0% | 668 ms | 1.1 s | 1.5 s | 131 MB | 202 MB | 8 |
| PDF to Markdown | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 221 ms | 2.1 s | 208 ms | 145 MB | 193 MB | 5 |
| PDF to text | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 94.1% | 633 ms | 1.1 s | 1.5 s | 128 MB | 201 MB | 9 |
| PDF to text | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 220 ms | 2.2 s | 209 ms | 145 MB | 193 MB | 5 |
| PDF to EPUB | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 91.6% | 770 ms | 1.3 s | 1.8 s | 142 MB | 214 MB | 7 |
| PDF to EPUB | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 368 ms | 3.5 s | 348 ms | 171 MB | 359 MB | 3 |
| PDF to SVG | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 49.5% | 378 ms | 626 ms | 740 ms | 121 MB | 244 MB | 14 |
| PDF to SVG | LibreOffice | 845 | 99.4% | 99.4% | 0.0% | 0.6% | 98.8% | 234 ms | 2.6 s | 225 ms | 148 MB | 227 MB | 5 |
| PDF to PDF/A-2b | Office Convert | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 100.0% | 366 ms | 429 ms | 671 ms | 108 MB | 128 MB | 17 |
| PDF to PDF/A-2b | LibreOffice | 845 | 100.0% | 100.0% | 0.0% | 0.0% | 99.0% | 265 ms | 935 ms | 224 ms | 145 MB | 199 MB | 15 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.73 | 0.83 | 0.94 | 0.98 | 0.84 | 0.97 | 1.00 | – |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.39 | 0.78 | 0.85 | 0.90 | 0.81 | 1.00 | 0.83 | – |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.81 | 0.80 | 0.94 | 0.98 | 0.83 | 1.00 | 1.00 | – |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.77 | 0.87 | 0.92 | 0.95 | 0.85 | 1.00 | 0.83 | – |
| PDF to Excel (XLSX) | Office Convert | 30 | 1.00 | – | – | 0.67 | 0.67 | 0.40 | – | 0.00 | – |
| PDF to CSV | Office Convert | 30 | – | – | – | 0.70 | 0.94 | 0.41 | – | – | – |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.94 | 0.98 | 0.64 | – | 1.00 | – |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | – |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.94 | 0.98 | 0.64 | – | 1.00 | – |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | – |
| PDF to text | Office Convert | 30 | – | – | – | 0.95 | 0.98 | 0.64 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.95 | 0.94 | 0.64 | – | 1.00 | – |
| PDF to EPUB | LibreOffice | 30 | 1.00 | – | – | 0.00 | 0.05 | 0.00 | – | 0.00 | – |
| PDF to SVG | Office Convert | 30 | – | 0.77 | – | – | – | – | 1.00 | 0.83 | – |
| PDF to SVG | LibreOffice | 29 | – | 0.34 | – | – | – | – | 0.47 | 0.83 | – |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | – |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.95 | 0.98 | 1.00 | 1.00 | 0.99 | 1.00 | 1.00 | – |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 771 files both converted: Office Convert keeps 89.9% of the text, LibreOffice 98.8%. Office Convert better on 3, LibreOffice better on 357, level on 411.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `edge-xlsx-mstemplates/xlsx-mst-d75b85c4-1d95.pdf` | LibreOffice | 4% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-68fc0e53-b09e.pdf` | LibreOffice | 8% | 100% |
| `xlsx-napierone/xlsx-nap-1322-xlsx.pdf` | LibreOffice | 9% | 100% |
| `trusted-xlsx-real/xlsx-real-nap-1322-xlsx.pdf` | LibreOffice | 9% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-a85a43d7-d51d.pdf` | LibreOffice | 10% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-03f73637-fb8c.pdf` | LibreOffice | 12% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-ebcaa05b-2f6c.pdf` | LibreOffice | 13% | 100% |
| `edge-xlsx-govuk/xlsx-govuk-8216395.pdf` | LibreOffice | 15% | 100% |
| `edge-xlsx-govuk/xlsx-govuk-9486480.pdf` | LibreOffice | 16% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-f81bbdcd-9d19.pdf` | LibreOffice | 17% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `edge-xlsx-mstemplates/xlsx-mst-d75b85c4-1d95.pdf` | ok | 4% |  |
| `edge-xlsx-mstemplates/xlsx-mst-68fc0e53-b09e.pdf` | ok | 8% |  |
| `trusted-xlsx-real/xlsx-real-nap-1322-xlsx.pdf` | ok | 9% |  |
| `xlsx-napierone/xlsx-nap-1322-xlsx.pdf` | ok | 9% |  |
| `edge-xlsx-govuk/xlsx-govuk-9435009.pdf` | ok | 10% |  |
| `edge-xlsx-mstemplates/xlsx-mst-a85a43d7-d51d.pdf` | ok | 10% |  |
| `edge-xlsx-mstemplates/xlsx-mst-03f73637-fb8c.pdf` | ok | 12% |  |
| `edge-xlsx-mstemplates/xlsx-mst-ebcaa05b-2f6c.pdf` | ok | 13% |  |
| `edge-xlsx-govuk/xlsx-govuk-8216395.pdf` | ok | 15% |  |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 771 files both converted: Office Convert keeps 90.5% of the text, LibreOffice 98.8%. Office Convert better on 3, LibreOffice better on 316, level on 452.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `edge-xlsx-mstemplates/xlsx-mst-d75b85c4-1d95.pdf` | LibreOffice | 4% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-68fc0e53-b09e.pdf` | LibreOffice | 8% | 100% |
| `xlsx-napierone/xlsx-nap-1322-xlsx.pdf` | LibreOffice | 9% | 100% |
| `trusted-xlsx-real/xlsx-real-nap-1322-xlsx.pdf` | LibreOffice | 9% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-a85a43d7-d51d.pdf` | LibreOffice | 10% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-03f73637-fb8c.pdf` | LibreOffice | 12% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-ebcaa05b-2f6c.pdf` | LibreOffice | 15% | 100% |
| `edge-xlsx-govuk/xlsx-govuk-8216395.pdf` | LibreOffice | 15% | 100% |
| `edge-xlsx-govuk/xlsx-govuk-9486480.pdf` | LibreOffice | 16% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-f81bbdcd-9d19.pdf` | LibreOffice | 17% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `edge-xlsx-mstemplates/xlsx-mst-d75b85c4-1d95.pdf` | ok | 4% |  |
| `edge-xlsx-mstemplates/xlsx-mst-68fc0e53-b09e.pdf` | ok | 8% |  |
| `xlsx-napierone/xlsx-nap-1322-xlsx.pdf` | ok | 9% |  |
| `trusted-xlsx-real/xlsx-real-nap-1322-xlsx.pdf` | ok | 9% |  |
| `edge-xlsx-govuk/xlsx-govuk-9435009.pdf` | ok | 10% |  |
| `edge-xlsx-mstemplates/xlsx-mst-a85a43d7-d51d.pdf` | ok | 10% |  |
| `edge-xlsx-mstemplates/xlsx-mst-03f73637-fb8c.pdf` | ok | 12% |  |
| `edge-xlsx-mstemplates/xlsx-mst-ebcaa05b-2f6c.pdf` | ok | 15% |  |
| `edge-xlsx-govuk/xlsx-govuk-8216395.pdf` | ok | 15% |  |

</details>

## PDF to Excel (XLSX)

Only one engine converts this.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `trusted-xlsx-real/xlsx-real-nap-3700-xlsx.pdf` | ok | 1% |  |
| `xlsx-napierone/xlsx-nap-3700-xlsx.pdf` | ok | 1% |  |
| `trusted-xlsx-real/xlsx-real-nap-0622-xlsx.pdf` | ok | 3% |  |
| `xlsx-napierone/xlsx-nap-0622-xlsx.pdf` | ok | 3% |  |
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-eu-eurostat-2d4c4daa6d.pdf` | ok | 6% |  |
| `trusted-xlsx-real/xlsx-real-nap-4782-xlsx.pdf` | ok | 10% |  |
| `xlsx-napierone/xlsx-nap-4782-xlsx.pdf` | ok | 10% |  |
| `trusted-xlsx-real/xlsx-real-nap-0607-xlsx.pdf` | ok | 11% |  |
| `xlsx-napierone/xlsx-nap-0607-xlsx.pdf` | ok | 11% |  |

</details>

## PDF to CSV

Only one engine converts this.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-govuk/xlsx-govuk-1713343.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-1900053.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-2242521.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-3971917.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-4152257.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-4161219.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-4167774.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-4186685.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-4189424.pdf` | ok | 0% |  |
| `edge-xlsx-govuk/xlsx-govuk-4210332.pdf` | ok | 0% |  |

</details>

## PDF to HTML

**Head to head** on 771 files both converted: Office Convert keeps 91.0% of the text, LibreOffice 0.0%. Office Convert better on 771, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `xlsx-poi/xlsx-poi-DataValidationEvaluations.pdf` | LibreOffice | 100% | 0% |
| `xlsx-poi/xlsx-poi-59026.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4839-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4827-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4650-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4595-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4499-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4386-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4284-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4081-xlsx.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `edge-xlsx-mstemplates/xlsx-mst-d75b85c4-1d95.pdf` | ok | 7% |  |
| `edge-xlsx-mstemplates/xlsx-mst-03f73637-fb8c.pdf` | ok | 12% |  |
| `edge-xlsx-govuk/xlsx-govuk-8216395.pdf` | ok | 16% |  |
| `edge-xlsx-govuk/xlsx-govuk-9486480.pdf` | ok | 16% |  |
| `edge-xlsx-mstemplates/xlsx-mst-f81bbdcd-9d19.pdf` | ok | 18% |  |
| `edge-xlsx-govuk/xlsx-govuk-9486482.pdf` | ok | 20% |  |
| `edge-xlsx-govuk/xlsx-govuk-7415431.pdf` | ok | 24% |  |
| `trusted-xlsx-real/xlsx-real-nap-3306-xlsx.pdf` | ok | 25% |  |
| `xlsx-napierone/xlsx-nap-3306-xlsx.pdf` | ok | 25% |  |

</details>

## PDF to Markdown

**Head to head** on 771 files both converted: Office Convert keeps 94.0% of the text, LibreOffice 0.0%. Office Convert better on 771, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `xlsx-poi/xlsx-poi-TextFormatTests.pdf` | LibreOffice | 100% | 0% |
| `xlsx-poi/xlsx-poi-DataValidationEvaluations.pdf` | LibreOffice | 100% | 0% |
| `xlsx-poi/xlsx-poi-59026.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4839-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4827-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4650-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4595-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4499-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4386-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4284-xlsx.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `trusted-xlsx-real/xlsx-real-nap-2018-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-2018-xlsx.pdf` | ok | 26% |  |
| `trusted-xlsx-real/xlsx-real-nap-4782-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-4782-xlsx.pdf` | ok | 26% |  |
| `trusted-xlsx-real/xlsx-real-nap-3306-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-3306-xlsx.pdf` | ok | 26% |  |
| `edge-xlsx-govuk/xlsx-govuk-5241526.pdf` | ok | 38% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-eu-eurostat-4e67a95501.pdf` | ok | 43% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-us-epa-240b8ad3f2.pdf` | ok | 44% |  |

</details>

## PDF to text

**Head to head** on 771 files both converted: Office Convert keeps 94.1% of the text, LibreOffice 0.0%. Office Convert better on 771, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `xlsx-poi/xlsx-poi-TextFormatTests.pdf` | LibreOffice | 100% | 0% |
| `xlsx-poi/xlsx-poi-59026.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4839-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4827-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4650-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4595-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4499-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4386-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4382-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4284-xlsx.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `trusted-xlsx-real/xlsx-real-nap-2018-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-2018-xlsx.pdf` | ok | 26% |  |
| `trusted-xlsx-real/xlsx-real-nap-3306-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-3306-xlsx.pdf` | ok | 26% |  |
| `trusted-xlsx-real/xlsx-real-nap-4782-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-4782-xlsx.pdf` | ok | 26% |  |
| `edge-xlsx-govuk/xlsx-govuk-5241526.pdf` | ok | 38% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-eu-eurostat-4e67a95501.pdf` | ok | 42% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-us-epa-240b8ad3f2.pdf` | ok | 44% |  |

</details>

## PDF to EPUB

**Head to head** on 771 files both converted: Office Convert keeps 91.6% of the text, LibreOffice 0.0%. Office Convert better on 771, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `xlsx-poi/xlsx-poi-DataValidationEvaluations.pdf` | LibreOffice | 100% | 0% |
| `xlsx-poi/xlsx-poi-59026.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4839-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4827-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4650-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4595-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4386-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4284-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4081-xlsx.pdf` | LibreOffice | 100% | 0% |
| `xlsx-napierone/xlsx-nap-4016-xlsx.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `edge-xlsx-un/xlsx-un-unsd-global-indicator-framework-after-2026-refinement-arabic.pdf` | ok | 3% |  |
| `edge-xlsx-mstemplates/xlsx-mst-d75b85c4-1d95.pdf` | ok | 10% |  |
| `edge-xlsx-mstemplates/xlsx-mst-03f73637-fb8c.pdf` | ok | 13% |  |
| `edge-xlsx-mstemplates/xlsx-mst-f81bbdcd-9d19.pdf` | ok | 18% |  |
| `edge-xlsx-govuk/xlsx-govuk-9486480.pdf` | ok | 19% |  |
| `edge-xlsx-govuk/xlsx-govuk-8216395.pdf` | ok | 20% |  |
| `edge-xlsx-govuk/xlsx-govuk-9486482.pdf` | ok | 23% |  |
| `edge-xlsx-govuk/xlsx-govuk-7415431.pdf` | ok | 25% |  |
| `trusted-xlsx-real/xlsx-real-nap-3306-xlsx.pdf` | ok | 26% |  |
| `xlsx-napierone/xlsx-nap-3306-xlsx.pdf` | ok | 26% |  |

</details>

## PDF to SVG

**Head to head** on 766 files both converted: Office Convert keeps 49.5% of the text, LibreOffice 98.8%. Office Convert better on 0, LibreOffice better on 746, level on 20.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `trusted-xlsx-p2o/xlsx-p2o-gate-real-tabula_MultiColumn.pdf` | LibreOffice | 0% | 100% |
| `xlsx-napierone/xlsx-nap-1785-xlsx.pdf` | LibreOffice | 0% | 100% |
| `trusted-xlsx-real/xlsx-real-nap-1785-xlsx.pdf` | LibreOffice | 0% | 100% |
| `trusted-xlsx-p2o/xlsx-p2o-olmtab-25789807b5c2a0902bd441a2800606d5dfdd_pg13.pdf` | LibreOffice | 0% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-14a0058b-54c0.pdf` | LibreOffice | 0% | 100% |
| `trusted-xlsx-p2o/xlsx-p2o-roundtrip-rt03_merged.pdf` | LibreOffice | 0% | 100% |
| `edge-xlsx-usgov-eu/xlsx-ug-us-cdc-8dd133e5c8.pdf` | LibreOffice | 1% | 100% |
| `edge-xlsx-usgov-eu/xlsx-ug-us-epa-4c74fcce31.pdf` | LibreOffice | 1% | 100% |
| `edge-xlsx-mstemplates/xlsx-mst-a85a43d7-d51d.pdf` | LibreOffice | 1% | 100% |
| `trusted-xlsx-p2o/xlsx-p2o-roundtrip-rt11_multisheet.pdf` | LibreOffice | 2% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `trusted-xlsx-p2o/xlsx-p2o-gate-real-tabula_MultiColumn.pdf` | ok | 0% |  |
| `trusted-xlsx-real/xlsx-real-nap-1785-xlsx.pdf` | ok | 0% |  |
| `xlsx-napierone/xlsx-nap-1785-xlsx.pdf` | ok | 0% |  |
| `edge-xlsx-mstemplates/xlsx-mst-14a0058b-54c0.pdf` | ok | 0% |  |
| `trusted-xlsx-p2o/xlsx-p2o-olmtab-25789807b5c2a0902bd441a2800606d5dfdd_pg13.pdf` | ok | 0% |  |
| `trusted-xlsx-p2o/xlsx-p2o-roundtrip-rt03_merged.pdf` | ok | 0% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-us-cdc-8dd133e5c8.pdf` | ok | 1% |  |
| `edge-xlsx-usgov-eu/xlsx-ug-us-epa-4c74fcce31.pdf` | ok | 1% |  |
| `edge-xlsx-mstemplates/xlsx-mst-a85a43d7-d51d.pdf` | ok | 1% |  |
| `trusted-xlsx-p2o/xlsx-p2o-roundtrip-rt11_multisheet.pdf` | ok | 2% |  |

</details>

## PDF to PDF/A-2b

**Head to head** on 771 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 99.0%. Office Convert better on 59, LibreOffice better on 0, level on 712.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `xlsx-napierone/xlsx-nap-2018-xlsx.pdf` | LibreOffice | 100% | 42% |
| `trusted-xlsx-real/xlsx-real-nap-2018-xlsx.pdf` | LibreOffice | 100% | 42% |
| `xlsx-napierone/xlsx-nap-2886-xlsx.pdf` | LibreOffice | 100% | 66% |
| `trusted-xlsx-real/xlsx-real-nap-2886-xlsx.pdf` | LibreOffice | 100% | 66% |
| `edge-xlsx-usgov-eu/xlsx-ug-eu-eurostat-fc4590e92f.pdf` | LibreOffice | 100% | 71% |
| `xlsx-napierone/xlsx-nap-3306-xlsx.pdf` | LibreOffice | 100% | 71% |
| `trusted-xlsx-real/xlsx-real-nap-3306-xlsx.pdf` | LibreOffice | 100% | 71% |
| `edge-xlsx-usgov-eu/xlsx-ug-eu-eurostat-c06909ae29.pdf` | LibreOffice | 100% | 73% |
| `xls-lo-qa/xls-loqa-forum-mso-de-37362.pdf` | LibreOffice | 100% | 74% |
| `edge-xlsx-usgov-eu/xlsx-ug-eu-eurostat-4e67a95501.pdf` | LibreOffice | 100% | 76% |

</details>
