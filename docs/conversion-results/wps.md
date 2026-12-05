# wps

[All results](README.md) · machine `m5pro`

**Source:** WPS Office files derived from the Office set  
**Files:** 95  
**File names:** hashed (not a public corpus)  
**To investigate:** [3 files](issues/wps.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 95 | 100.0% | 96.8% | 0.0% | 0.0% | – | 636 ms | 1.6 s | 1.5 s | 180 MB | 359 MB | 73 |
| To PDF | LibreOffice | 95 | 44.2% | 44.2% | 55.8% | 0.0% | – | 217 ms | 367 ms | 180 ms | 191 MB | 220 MB | 38 |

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
| To PDF | LibreOffice | 11 | 1.00 | – | – | – | – | – | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## To PDF

Only one engine converts this.
