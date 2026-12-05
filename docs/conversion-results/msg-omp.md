# msg-omp

[All results](README.md) · machine `m5pro`

**Source:** outlook-message-parser test messages (Apache-2.0)  
**Files:** 29  
**File names:** published  
**To investigate:** [0 files](issues/msg-omp.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 29 | 100.0% | 100.0% | 0.0% | 0.0% | – | 445 ms | 575 ms | 965 ms | 129 MB | 177 MB | 3 |
| To PDF | LibreOffice | 29 | not supported | | | | | | | | | | |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 29 | 1.00 | – | – | – | – | – | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## To PDF

Only one engine converts this.
