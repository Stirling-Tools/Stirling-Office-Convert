# govdocs1-pdf

[All results](README.md) · machine `m5pro`

**Source:** GovDocs1 (Digital Corpora), threads 000-002: real US government files found on the web  
**Files:** 726  
**File names:** published  
**To investigate:** [322 files](issues/govdocs1-pdf.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 726 | 100.0% | 99.6% | 0.0% | 0.0% | 96.3% | 974 ms | 2.7 s | 2.5 s | 188 MB | 387 MB | 22 |
| PDF to Word (DOCX) | LibreOffice | 726 | 97.8% | 97.8% | 0.0% | 2.2% | 98.7% | 670 ms | 14.5 s | 675 ms | 193 MB | 709 MB | 6 |
| PDF to PowerPoint (PPTX) | Office Convert | 726 | 100.0% | 99.2% | 0.0% | 0.0% | 97.3% | 1.1 s | 3.6 s | 2.9 s | 200 MB | 440 MB | 18 |
| PDF to PowerPoint (PPTX) | LibreOffice | 726 | 99.9% | 99.9% | 0.0% | 0.1% | 98.6% | 486 ms | 5.4 s | 487 ms | 173 MB | 576 MB | 20 |
| PDF to HTML | Office Convert | 726 | 100.0% | 99.6% | 0.0% | 0.0% | 96.5% | 990 ms | 2.7 s | 2.5 s | 189 MB | 418 MB | 21 |
| PDF to HTML | LibreOffice | 726 | 97.8% | 97.8% | 0.0% | 2.2% | 0.0% | 903 ms | 16.1 s | 909 ms | 186 MB | 586 MB | 5 |
| PDF to Markdown | Office Convert | 726 | 100.0% | 99.6% | 0.0% | 0.0% | 95.6% | 971 ms | 2.8 s | 2.5 s | 188 MB | 389 MB | 21 |
| PDF to Markdown | LibreOffice | 726 | 97.9% | 97.9% | 0.0% | 2.1% | 0.0% | 443 ms | 13.7 s | 437 ms | 170 MB | 448 MB | 7 |
| PDF to text | Office Convert | 726 | 100.0% | 99.7% | 0.0% | 0.0% | 94.6% | 868 ms | 2.0 s | 2.2 s | 179 MB | 325 MB | 26 |
| PDF to text | LibreOffice | 726 | 97.9% | 97.9% | 0.0% | 2.1% | 0.0% | 443 ms | 13.8 s | 435 ms | 170 MB | 448 MB | 7 |
| PDF to EPUB | Office Convert | 726 | 100.0% | 99.6% | 0.0% | 0.0% | 96.5% | 956 ms | 2.7 s | 2.6 s | 196 MB | 396 MB | 22 |
| PDF to EPUB | LibreOffice | 726 | 97.7% | 97.7% | 0.0% | 2.3% | 0.2% | 722 ms | 16.6 s | 708 ms | 210 MB | 871 MB | 6 |
| PDF to SVG | Office Convert | 726 | 100.0% | 100.0% | 0.0% | 0.0% | 83.4% | 571 ms | 2.1 s | 1.3 s | 164 MB | 435 MB | 33 |
| PDF to SVG | LibreOffice | 726 | 92.7% | 92.7% | 5.4% | 1.9% | 98.7% | 459 ms | 16.2 s | 468 ms | 174 MB | 528 MB | 7 |
| PDF to PDF/A-2b | Office Convert | 726 | 99.6% | 99.6% | 0.0% | 0.4% | 100.0% | 517 ms | 867 ms | 1.2 s | 129 MB | 244 MB | 50 |
| PDF to PDF/A-2b | LibreOffice | 726 | 99.9% | 99.9% | 0.0% | 0.1% | 99.2% | 443 ms | 6.9 s | 434 ms | 173 MB | 543 MB | 16 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.61 | 0.52 | 0.97 | 0.99 | 0.91 | 0.89 | 0.93 | 0.79 |
| PDF to Word (DOCX) | LibreOffice | 29 | 1.00 | 0.54 | 0.69 | 0.85 | 0.96 | 0.76 | 1.00 | 1.00 | 0.00 |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.81 | 0.68 | 0.98 | 0.99 | 0.92 | 1.00 | 0.97 | 0.79 |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.84 | 0.89 | 0.98 | 0.99 | 0.91 | 1.00 | 1.00 | 0.00 |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.97 | 0.97 | 0.87 | – | 0.91 | 0.79 |
| PDF to HTML | LibreOffice | 29 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | 0.00 |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.97 | 0.96 | 0.87 | – | 0.96 | 0.79 |
| PDF to Markdown | LibreOffice | 29 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to text | Office Convert | 30 | – | – | – | 0.98 | 0.98 | 0.88 | – | – | – |
| PDF to text | LibreOffice | 29 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.97 | 0.95 | 0.87 | – | 0.94 | 0.79 |
| PDF to EPUB | LibreOffice | 27 | 1.00 | – | – | 0.00 | 0.26 | 0.00 | – | 0.00 | 0.00 |
| PDF to SVG | Office Convert | 30 | – | 0.58 | – | – | – | – | 1.00 | 1.00 | 0.79 |
| PDF to SVG | LibreOffice | 26 | – | 0.17 | – | – | – | – | 0.26 | 1.00 | 0.57 |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 0.98 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.91 | 0.92 | 0.99 | 0.99 | 0.92 | 1.00 | 1.00 | 0.00 |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 667 files both converted: Office Convert keeps 96.3% of the text, LibreOffice 98.7%. Office Convert better on 5, LibreOffice better on 153, level on 509.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `002/002358.pdf` | LibreOffice | 100% | 0% |
| `002/002086.pdf` | LibreOffice | 100% | 0% |
| `002/002844.pdf` | LibreOffice | 100% | 0% |
| `001/001028.pdf` | LibreOffice | 99% | 0% |
| `001/001024.pdf` | LibreOffice | 99% | 0% |
| `001/001071.pdf` | LibreOffice | 98% | 0% |
| `000/000887.pdf` | LibreOffice | 97% | 0% |
| `000/000331.pdf` | LibreOffice | 96% | 0% |
| `002/002397.pdf` | LibreOffice | 95% | 0% |
| `001/001290.pdf` | LibreOffice | 94% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `001/001770.pdf` | ok | 3% |  |
| `002/002910.pdf` | ok | 3% |  |
| `001/001157.pdf` | ok | 4% |  |
| `001/001494.pdf` | ok | 7% |  |
| `002/002678.pdf` | ok | 19% |  |
| `002/002934.pdf` | ok | 32% |  |
| `002/002180.pdf` | ok | 37% |  |
| `000/000024.pdf` | ok | 43% |  |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 680 files both converted: Office Convert keeps 97.3% of the text, LibreOffice 98.6%. Office Convert better on 13, LibreOffice better on 60, level on 607.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `001/001770.pdf` | LibreOffice | 3% | 96% |
| `001/001157.pdf` | LibreOffice | 4% | 92% |
| `001/001494.pdf` | LibreOffice | 7% | 90% |
| `002/002910.pdf` | LibreOffice | 3% | 78% |
| `002/002935.pdf` | LibreOffice | 73% | 0% |
| `002/002180.pdf` | LibreOffice | 39% | 98% |
| `001/001720.pdf` | LibreOffice | 47% | 96% |
| `001/001775.pdf` | LibreOffice | 51% | 93% |
| `002/002723.pdf` | LibreOffice | 56% | 79% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `001/001770.pdf` | ok | 3% |  |
| `002/002910.pdf` | ok | 3% |  |
| `001/001157.pdf` | ok | 4% |  |
| `001/001494.pdf` | ok | 7% |  |
| `002/002180.pdf` | ok | 39% |  |
| `001/001720.pdf` | ok | 47% |  |

</details>

## PDF to HTML

**Head to head** on 666 files both converted: Office Convert keeps 96.5% of the text, LibreOffice 0.0%. Office Convert better on 666, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `002/002986.pdf` | LibreOffice | 100% | 0% |
| `002/002948.pdf` | LibreOffice | 100% | 0% |
| `002/002866.pdf` | LibreOffice | 100% | 0% |
| `002/002860.pdf` | LibreOffice | 100% | 0% |
| `002/002859.pdf` | LibreOffice | 100% | 0% |
| `002/002853.pdf` | LibreOffice | 100% | 0% |
| `002/002848.pdf` | LibreOffice | 100% | 0% |
| `002/002843.pdf` | LibreOffice | 100% | 0% |
| `002/002839.pdf` | LibreOffice | 100% | 0% |
| `002/002837.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `001/001770.pdf` | ok | 3% |  |
| `002/002910.pdf` | ok | 3% |  |
| `001/001157.pdf` | ok | 4% |  |
| `001/001494.pdf` | ok | 7% |  |
| `002/002180.pdf` | ok | 40% |  |
| `000/000024.pdf` | ok | 43% |  |

</details>

## PDF to Markdown

**Head to head** on 667 files both converted: Office Convert keeps 95.6% of the text, LibreOffice 0.0%. Office Convert better on 667, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `002/002986.pdf` | LibreOffice | 100% | 0% |
| `002/002948.pdf` | LibreOffice | 100% | 0% |
| `002/002922.pdf` | LibreOffice | 100% | 0% |
| `002/002866.pdf` | LibreOffice | 100% | 0% |
| `002/002864.pdf` | LibreOffice | 100% | 0% |
| `002/002860.pdf` | LibreOffice | 100% | 0% |
| `002/002859.pdf` | LibreOffice | 100% | 0% |
| `002/002853.pdf` | LibreOffice | 100% | 0% |
| `002/002848.pdf` | LibreOffice | 100% | 0% |
| `002/002843.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `002/002608.pdf` | ok | 5% |  |
| `001/001770.pdf` | ok | 5% |  |
| `001/001157.pdf` | ok | 5% |  |
| `002/002910.pdf` | ok | 6% |  |
| `001/001494.pdf` | ok | 10% |  |
| `000/000208.pdf` | ok | 16% |  |
| `000/000159.pdf` | ok | 28% |  |
| `002/002731.pdf` | ok | 38% |  |
| `002/002839.pdf` | ok | 38% |  |
| `002/002180.pdf` | ok | 42% |  |

</details>

## PDF to text

**Head to head** on 667 files both converted: Office Convert keeps 94.8% of the text, LibreOffice 0.0%. Office Convert better on 666, LibreOffice better on 0, level on 1.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `002/002988.pdf` | LibreOffice | 100% | 0% |
| `002/002986.pdf` | LibreOffice | 100% | 0% |
| `002/002980.pdf` | LibreOffice | 100% | 0% |
| `002/002948.pdf` | LibreOffice | 100% | 0% |
| `002/002937.pdf` | LibreOffice | 100% | 0% |
| `002/002922.pdf` | LibreOffice | 100% | 0% |
| `002/002914.pdf` | LibreOffice | 100% | 0% |
| `002/002866.pdf` | LibreOffice | 100% | 0% |
| `002/002864.pdf` | LibreOffice | 100% | 0% |
| `002/002860.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `000/000746.pdf` | ok | 0% |  |
| `001/001770.pdf` | ok | 3% |  |
| `002/002910.pdf` | ok | 3% |  |
| `001/001157.pdf` | ok | 3% |  |
| `001/001494.pdf` | ok | 6% |  |
| `002/002186.pdf` | ok | 8% |  |
| `002/002200.pdf` | ok | 18% |  |
| `002/002844.pdf` | ok | 31% |  |
| `002/002202.pdf` | ok | 33% |  |
| `002/002180.pdf` | ok | 41% |  |

</details>

## PDF to EPUB

**Head to head** on 665 files both converted: Office Convert keeps 96.5% of the text, LibreOffice 0.2%. Office Convert better on 665, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `002/002948.pdf` | LibreOffice | 100% | 0% |
| `002/002866.pdf` | LibreOffice | 100% | 0% |
| `002/002860.pdf` | LibreOffice | 100% | 0% |
| `002/002859.pdf` | LibreOffice | 100% | 0% |
| `002/002853.pdf` | LibreOffice | 100% | 0% |
| `002/002848.pdf` | LibreOffice | 100% | 0% |
| `002/002843.pdf` | LibreOffice | 100% | 0% |
| `002/002837.pdf` | LibreOffice | 100% | 0% |
| `002/002733.pdf` | LibreOffice | 100% | 0% |
| `002/002691.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `001/001770.pdf` | ok | 3% |  |
| `002/002910.pdf` | ok | 3% |  |
| `001/001157.pdf` | ok | 4% |  |
| `001/001494.pdf` | ok | 7% |  |
| `002/002180.pdf` | ok | 40% |  |
| `000/000024.pdf` | ok | 44% |  |

</details>

## PDF to SVG

**Head to head** on 630 files both converted: Office Convert keeps 86.0% of the text, LibreOffice 98.7%. Office Convert better on 1, LibreOffice better on 327, level on 302.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `000/000314.pdf` | LibreOffice | 100% | 0% |
| `001/001370.pdf` | LibreOffice | 99% | 0% |
| `000/000028.pdf` | LibreOffice | 0% | 99% |
| `002/002481.pdf` | LibreOffice | 99% | 0% |
| `001/001257.pdf` | LibreOffice | 99% | 0% |
| `000/000236.pdf` | LibreOffice | 1% | 100% |
| `000/000025.pdf` | LibreOffice | 0% | 98% |
| `000/000016.pdf` | LibreOffice | 0% | 98% |
| `002/002980.pdf` | LibreOffice | 2% | 100% |
| `000/000628.pdf` | LibreOffice | 3% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `000/000016.pdf` | ok | 0% |  |
| `000/000025.pdf` | ok | 0% |  |
| `000/000028.pdf` | ok | 0% |  |
| `002/002184.pdf` | ok | 0% |  |
| `000/000236.pdf` | ok | 1% |  |
| `002/002980.pdf` | ok | 2% |  |
| `001/001157.pdf` | ok | 3% |  |
| `000/000628.pdf` | ok | 3% |  |
| `002/002183.pdf` | ok | 5% |  |
| `001/001494.pdf` | ok | 5% |  |

</details>

## PDF to PDF/A-2b

**Head to head** on 676 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 99.3%. Office Convert better on 48, LibreOffice better on 0, level on 628.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `000/000839.pdf` | LibreOffice | 100% | 0% |
| `000/000152.pdf` | LibreOffice | 0% | 99% |
| `002/002699.pdf` | LibreOffice | 0% | 97% |
| `002/002186.pdf` | LibreOffice | 0% | 96% |
| `001/001157.pdf` | LibreOffice | 100% | 47% |
| `001/001389.pdf` | LibreOffice | 100% | 56% |
| `002/002934.pdf` | LibreOffice | 100% | 73% |
| `002/002910.pdf` | LibreOffice | 100% | 78% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `000/000152.pdf` | invalid | 100% |  |
| `002/002186.pdf` | invalid | 100% |  |
| `002/002699.pdf` | invalid | 100% |  |

</details>
