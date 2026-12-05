# markdown

[All results](README.md) · machine `m5pro`

**Source:** Public project READMEs and docs (MIT/Apache/CC)  
**Files:** 40  
**File names:** published  
**To investigate:** [2 files](issues/markdown.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 40 | 100.0% | 100.0% | 0.0% | 0.0% | 95.6% | 672 ms | 1.2 s | 1.7 s | 168 MB | 396 MB | 30 |
| To PDF | LibreOffice | 40 | 100.0% | 100.0% | 0.0% | 0.0% | 94.9% | 167 ms | 696 ms | 148 ms | 152 MB | 232 MB | 99 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 30 | 1.00 | – | – | – | – | – | – | – | – |
| To PDF | LibreOffice | 30 | 1.00 | – | – | – | – | – | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## To PDF

**Head to head** on 40 files both converted: Office Convert keeps 95.6% of the text, LibreOffice 94.9%. Office Convert better on 13, LibreOffice better on 5, level on 22.
