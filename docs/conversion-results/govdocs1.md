# govdocs1

[All results](README.md) · machine `m5pro`

**Source:** GovDocs1 (Digital Corpora), threads 000-002: real US government files found on the web  
**Files:** 1805  
**File names:** published  
**To investigate:** [128 files](issues/govdocs1.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 1805 | 97.5% | 96.3% | 2.5% | 0.0% | 96.2% | 671 ms | 1.6 s | 1.5 s | 131 MB | 319 MB | 110 |
| To PDF | LibreOffice | 1805 | 96.9% | 96.9% | 2.4% | 0.7% | 94.0% | 171 ms | 1.8 s | 142 ms | 147 MB | 260 MB | 86 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 29 | 1.00 | 0.64 | 0.56 | 0.98 | 0.98 | 0.91 | 0.94 | 0.58 | 0.97 |

See [how fidelity is scored](README.md#fidelity).

## To PDF

**Head to head** on 1094 files both converted: Office Convert keeps 96.3% of the text, LibreOffice 94.0%. Office Convert better on 118, LibreOffice better on 56, level on 920.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `001/001429.html` | LibreOffice | 100% | 0% |
| `001/001413.html` | LibreOffice | 100% | 0% |
| `002/002927.html` | LibreOffice | 0% | 100% |
| `002/002765.html` | LibreOffice | 100% | 1% |
| `000/000063.html` | LibreOffice | 100% | 1% |
| `000/000740.html` | LibreOffice | 100% | 0% |
| `002/002940.html` | LibreOffice | 98% | 0% |
| `001/001548.html` | LibreOffice | 98% | 0% |
| `002/002002.html` | LibreOffice | 0% | 98% |
| `002/002545.html` | LibreOffice | 99% | 1% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `002/002002.html` | ok | 0% |  |
| `002/002894.html` | ok | 0% |  |
| `002/002927.html` | ok | 0% |  |
| `002/002898.html` | ok | 2% |  |
| `001/001774.html` | ok | 3% |  |
| `001/001520.html` | ok | 9% |  |
| `001/001773.html` | ok | 10% |  |
| `000/000425.html` | ok | 20% |  |
| `000/000075.html` | ok | 24% |  |
| `001/001082.html` | ok | 24% |  |

</details>
