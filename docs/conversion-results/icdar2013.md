# icdar2013

[All results](README.md) · machine `m5pro`

**Source:** ICDAR 2013 Table Competition, corrected 2023 (CDLA-Permissive-2.0), cell-level ground truth  
**Files:** 125  
**File names:** published  
**To investigate:** [76 files](issues/icdar2013.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 97.7% | 672 ms | 973 ms | 1.5 s | 138 MB | 203 MB | 5 |
| PDF to Word (DOCX) | LibreOffice | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 99.4% | 278 ms | 1.0 s | 239 ms | 156 MB | 206 MB | 6 |
| PDF to Excel (XLSX) | Office Convert | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 90.6% | 574 ms | 774 ms | 1.3 s | 128 MB | 174 MB | 6 |
| PDF to Excel (XLSX) | LibreOffice | 125 | not supported | | | | | | | | | | |
| PDF to CSV | Office Convert | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 28.7% | 569 ms | 730 ms | 1.2 s | 126 MB | 171 MB | 6 |
| PDF to CSV | LibreOffice | 125 | not supported | | | | | | | | | | |
| PDF to HTML | Office Convert | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 98.0% | 718 ms | 1.1 s | 1.6 s | 140 MB | 198 MB | 4 |
| PDF to HTML | LibreOffice | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 342 ms | 1.2 s | 311 ms | 158 MB | 181 MB | 5 |
| PDF to Markdown | Office Convert | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 98.1% | 727 ms | 985 ms | 1.6 s | 137 MB | 200 MB | 4 |
| PDF to Markdown | LibreOffice | 125 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 185 ms | 689 ms | 173 ms | 146 MB | 165 MB | 7 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.77 | 0.79 | 0.99 | 0.99 | 0.92 | 0.94 | 0.86 | 0.00 |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.47 | 0.65 | 0.79 | 0.97 | 0.72 | 1.00 | 0.94 | 0.00 |
| PDF to Excel (XLSX) | Office Convert | 30 | 1.00 | – | – | 0.87 | 0.83 | 0.72 | – | 0.00 | 0.00 |
| PDF to CSV | Office Convert | 30 | – | – | – | 0.35 | 1.00 | 0.21 | – | – | – |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.99 | 0.99 | 0.82 | – | 0.91 | 0.00 |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | 0.00 |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.98 | 1.00 | 0.81 | – | 0.92 | 0.00 |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 125 files both converted: Office Convert keeps 97.7% of the text, LibreOffice 99.4%. Office Convert better on 0, LibreOffice better on 30, level on 95.

## PDF to Excel (XLSX)

Only one engine converts this.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `competition-dataset-us/us-018.pdf` | ok | 42% |  |
| `eu-dataset/eu-020.pdf` | ok | 45% |  |
| `eu-dataset/eu-028.pdf` | ok | 49% |  |

</details>

## PDF to CSV

Only one engine converts this.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `us-gov-dataset/us-009.pdf` | ok | 0% |  |
| `eu-dataset/eu-009.pdf` | ok | 1% |  |
| `eu-dataset/eu-006.pdf` | ok | 1% |  |
| `competition-dataset-us/us-006.pdf` | ok | 1% |  |
| `eu-dataset/eu-025.pdf` | ok | 1% |  |
| `eu-dataset/eu-034.pdf` | ok | 1% |  |
| `competition-dataset-us/us-039.pdf` | ok | 1% |  |
| `competition-dataset-eu/eu-026.pdf` | ok | 2% |  |
| `competition-dataset-us/us-038.pdf` | ok | 2% |  |
| `competition-dataset-us/us-040.pdf` | ok | 2% |  |

</details>

## PDF to HTML

**Head to head** on 125 files both converted: Office Convert keeps 98.0% of the text, LibreOffice 0.0%. Office Convert better on 125, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `us-gov-dataset/us-023.pdf` | LibreOffice | 100% | 0% |
| `us-gov-dataset/us-014.pdf` | LibreOffice | 100% | 0% |
| `us-gov-dataset/us-001.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-030.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-029.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-028.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-020.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-019.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-016.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-009.pdf` | LibreOffice | 100% | 0% |

</details>

## PDF to Markdown

**Head to head** on 125 files both converted: Office Convert keeps 98.1% of the text, LibreOffice 0.0%. Office Convert better on 125, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `us-gov-dataset/us-024.pdf` | LibreOffice | 100% | 0% |
| `us-gov-dataset/us-023.pdf` | LibreOffice | 100% | 0% |
| `us-gov-dataset/us-014.pdf` | LibreOffice | 100% | 0% |
| `us-gov-dataset/us-001.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-032.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-031.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-030.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-029.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-028.pdf` | LibreOffice | 100% | 0% |
| `eu-dataset/eu-020.pdf` | LibreOffice | 100% | 0% |

</details>
