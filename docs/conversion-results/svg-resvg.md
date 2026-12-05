# svg-resvg

[All results](README.md) · machine `m5pro`

**Source:** resvg test suite (MIT/Apache-2.0)  
**Files:** 1901  
**File names:** published  
**To investigate:** [0 files](issues/svg-resvg.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 1901 | 100.0% | 100.0% | 0.0% | 0.0% | – | 268 ms | 421 ms | 524 ms | 90 MB | 112 MB | 3 |
| To PDF | LibreOffice | 1901 | 99.6% | 99.6% | 0.2% | 0.3% | – | 118 ms | 173 ms | 100 ms | 131 MB | 136 MB | 8 |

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

Only one engine converts this.
