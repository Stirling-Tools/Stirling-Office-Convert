# xps-wds

[All results](README.md) · machine `m5pro`

**Source:** Microsoft Windows-driver-samples print XPS (MIT)  
**Files:** 378  
**File names:** published  
**To investigate:** [93 files](issues/xps-wds.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 378 | 84.9% | 75.4% | 15.1% | 0.0% | – | 317 ms | 367 ms | 554 ms | 89 MB | 101 MB | 3 |
| To PDF | LibreOffice | 378 | not supported | | | | | | | | | | |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| To PDF | Office Convert | 27 | 1.00 | – | – | – | – | – | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## To PDF

Only one engine converts this.
