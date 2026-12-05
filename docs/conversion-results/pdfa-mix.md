# pdfa-mix

[All results](README.md) · machine `m5pro`

**Source:** Mixed sample from the above plus downloaded real-world PDFs  
**Files:** 780  
**File names:** hashed (not a public corpus)  
**To investigate:** [7 files](issues/pdfa-mix.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to PDF/A-1b | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 100.0% | 418 ms | 1.4 s | 862 ms | 113 MB | 283 MB | 48 |
| PDF to PDF/A-1b | LibreOffice | 780 | 95.9% | 95.9% | 0.3% | 3.8% | 87.2% | 216 ms | 2.9 s | 180 ms | 143 MB | 619 MB | 6 |
| PDF to PDF/A-2b | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 100.0% | 418 ms | 622 ms | 789 ms | 108 MB | 140 MB | 28 |
| PDF to PDF/A-2b | LibreOffice | 780 | 99.0% | 99.0% | 0.3% | 0.8% | 96.7% | 216 ms | 1.7 s | 179 ms | 142 MB | 250 MB | 11 |
| PDF to PDF/A-2u | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 99.9% | 425 ms | 668 ms | 818 ms | 109 MB | 143 MB | 27 |
| PDF to PDF/A-2u | LibreOffice | 780 | not supported | | | | | | | | | | |
| PDF to PDF/A-3b | Office Convert | 780 | 99.9% | 99.9% | 0.1% | 0.0% | 100.0% | 420 ms | 623 ms | 799 ms | 108 MB | 141 MB | 28 |
| PDF to PDF/A-3b | LibreOffice | 780 | 99.0% | 99.0% | 0.3% | 0.8% | 96.7% | 216 ms | 1.7 s | 177 ms | 142 MB | 250 MB | 11 |
| PDF to PDF/A-4 | Office Convert | 780 | 99.7% | 99.7% | 0.1% | 0.1% | 100.0% | 370 ms | 583 ms | 722 ms | 108 MB | 142 MB | 30 |
| PDF to PDF/A-4 | LibreOffice | 780 | 98.1% | 98.1% | 0.3% | 1.7% | 96.7% | 215 ms | 1.7 s | 175 ms | 143 MB | 250 MB | 11 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to PDF/A-1b | Office Convert | 30 | 1.00 | 0.99 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-1b | LibreOffice | 28 | 1.00 | 0.91 | 0.79 | 0.83 | 0.89 | 0.80 | 1.00 | 0.98 | 0.00 |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.92 | 0.92 | 0.96 | 0.97 | 0.93 | 1.00 | 1.00 | 0.00 |
| PDF to PDF/A-2u | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-3b | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-3b | LibreOffice | 30 | 1.00 | 0.92 | 0.92 | 0.96 | 0.97 | 0.93 | 1.00 | 1.00 | 0.00 |
| PDF to PDF/A-4 | Office Convert | 30 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-4 | LibreOffice | 30 | 1.00 | 0.92 | 0.92 | 0.96 | 0.97 | 0.93 | 1.00 | 1.00 | 0.00 |

See [how fidelity is scored](README.md#fidelity).

## PDF to PDF/A-1b

**Head to head** on 645 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 87.2%. Office Convert better on 173, LibreOffice better on 1, level on 471.

## PDF to PDF/A-2b

**Head to head** on 666 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 96.7%. Office Convert better on 93, LibreOffice better on 1, level on 572.

## PDF to PDF/A-2u

Only one engine converts this.

## PDF to PDF/A-3b

**Head to head** on 666 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 96.7%. Office Convert better on 93, LibreOffice better on 1, level on 572.

## PDF to PDF/A-4

**Head to head** on 659 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 96.7%. Office Convert better on 93, LibreOffice better on 1, level on 565.
