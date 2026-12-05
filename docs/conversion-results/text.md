# text

[All results](README.md) · machine `m5pro`

**Source:** Text and table files  
**Files:** 36  
**File names:** hashed (not a public corpus)  
**To investigate:** [10 files](issues/text.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 36 | 100.0% | 100.0% | 0.0% | 0.0% | 94.6% | 420 ms | 623 ms | 800 ms | 118 MB | 191 MB | 58 |
| To PDF | LibreOffice | 36 | 100.0% | 100.0% | 0.0% | 0.0% | 90.8% | 123 ms | 226 ms | 117 ms | 142 MB | 166 MB | 44 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 30 | 1.00 | 0.74 | 0.84 | 0.95 | 0.94 | 0.91 | 1.00 | – | – |
| To PDF | LibreOffice | 4 | 1.00 | – | – | – | – | – | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## To PDF

**Head to head** on 22 files both converted: Office Convert keeps 94.6% of the text, LibreOffice 90.8%. Office Convert better on 4, LibreOffice better on 3, level on 15.
