# office-lo

[All results](README.md) · machine `m5pro`

**Source:** Derived by LibreOffice from the Office set  
**Files:** 1538  
**File names:** hashed (not a public corpus)  
**To investigate:** [44 files](issues/office-lo.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 1538 | 100.0% | 99.9% | 0.0% | 0.0% | 96.4% | 578 ms | 1.5 s | 1.2 s | 130 MB | 204 MB | 13 |
| To PDF | LibreOffice | 1538 | 99.9% | 99.9% | 0.0% | 0.1% | 96.8% | 215 ms | 1.1 s | 173 ms | 152 MB | 220 MB | 21 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 30 | 1.00 | 0.79 | 0.78 | 1.00 | 0.99 | 0.94 | 0.96 | 0.88 | 1.00 |

See [how fidelity is scored](README.md#fidelity).

## To PDF

**Head to head** on 704 files both converted: Office Convert keeps 96.4% of the text, LibreOffice 96.8%. Office Convert better on 30, LibreOffice better on 36, level on 638.
