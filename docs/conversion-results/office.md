# office

[All results](README.md) · machine `m5pro`

**Source:** Mixed Office documents  
**Files:** 5350  
**File names:** hashed (not a public corpus)  
**To investigate:** [241 files](issues/office.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 5350 | 100.0% | 99.7% | 0.0% | 0.0% | 97.1% | 1.0 s | 2.5 s | 1.6 s | 136 MB | 269 MB | 62 |
| To PDF | LibreOffice | 5350 | 99.8% | 99.8% | 0.0% | 0.2% | 96.8% | 268 ms | 2.7 s | 242 ms | 162 MB | 345 MB | 84 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 30 | 1.00 | 0.75 | 0.71 | 0.98 | 0.99 | 0.96 | 0.95 | 0.87 | 0.91 |

See [how fidelity is scored](README.md#fidelity).

## To PDF

**Head to head** on 4687 files both converted: Office Convert keeps 97.1% of the text, LibreOffice 96.8%. Office Convert better on 266, LibreOffice better on 138, level on 4283.
