# psd-12m

[All results](README.md) · machine `m5pro`

**Source:** TwelveMonkeys imageio-psd test files (BSD-3-Clause)  
**Files:** 36  
**File names:** published  
**To investigate:** [1 files](issues/psd-12m.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 36 | 100.0% | 97.2% | 0.0% | 0.0% | – | 269 ms | 368 ms | 519 ms | 78 MB | 80 MB | 4 |
| To PDF | LibreOffice | 36 | 80.6% | 80.6% | 19.4% | 0.0% | – | 119 ms | 174 ms | 106 ms | 131 MB | 143 MB | 8 |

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
| To PDF | LibreOffice | 23 | 1.00 | – | – | – | – | – | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## To PDF

Only one engine converts this.
