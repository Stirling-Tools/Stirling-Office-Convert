# decks

[All results](README.md) · machine `m5pro`

**Source:** Generated presentation decks  
**Files:** 10  
**File names:** published  
**To investigate:** [8 files](issues/decks.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 92.6% | 884 ms | 1.6 s | 1.7 s | 189 MB | 258 MB | 5 |
| PDF to Word (DOCX) | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 99.6% | 319 ms | 1.1 s | 276 ms | 165 MB | 196 MB | 8 |
| PDF to PowerPoint (PPTX) | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 98.4% | 622 ms | 1.3 s | 1.2 s | 130 MB | 275 MB | 5 |
| PDF to PowerPoint (PPTX) | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 99.6% | 218 ms | 1.1 s | 218 ms | 148 MB | 181 MB | 8 |
| PDF to HTML | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 97.6% | 821 ms | 1.3 s | 1.7 s | 182 MB | 250 MB | 5 |
| PDF to HTML | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 1.2 s | 10.0 s | 1.3 s | 162 MB | 219 MB | 1 |
| PDF to Markdown | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 97.5% | 817 ms | 1.5 s | 1.7 s | 179 MB | 257 MB | 5 |
| PDF to Markdown | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 218 ms | 1.1 s | 202 ms | 150 MB | 180 MB | 9 |
| PDF to text | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 98.0% | 572 ms | 721 ms | 1.3 s | 126 MB | 140 MB | 7 |
| PDF to text | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 223 ms | 1.1 s | 197 ms | 150 MB | 180 MB | 8 |
| PDF to EPUB | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 97.4% | 926 ms | 1.5 s | 1.8 s | 184 MB | 257 MB | 4 |
| PDF to EPUB | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 419 ms | 1.1 s | 398 ms | 178 MB | 196 MB | 7 |
| PDF to SVG | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 99.6% | 366 ms | 721 ms | 613 ms | 104 MB | 144 MB | 10 |
| PDF to SVG | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 99.6% | 217 ms | 1.1 s | 190 ms | 147 MB | 184 MB | 9 |
| PDF to PDF/A-2b | Office Convert | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 100.0% | 325 ms | 372 ms | 673 ms | 105 MB | 108 MB | 12 |
| PDF to PDF/A-2b | LibreOffice | 10 | 100.0% | 100.0% | 0.0% | 0.0% | 99.0% | 218 ms | 1.3 s | 200 ms | 147 MB | 196 MB | 7 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 10 | 1.00 | 0.95 | 0.93 | 0.94 | 1.00 | 0.94 | 1.00 | 0.85 | 1.00 |
| PDF to Word (DOCX) | LibreOffice | 10 | 1.00 | 0.45 | 0.66 | 0.92 | 0.93 | 0.86 | 1.00 | 0.70 | 0.00 |
| PDF to PowerPoint (PPTX) | Office Convert | 10 | 1.00 | 0.90 | 0.67 | 0.98 | 0.98 | 0.96 | 1.00 | 0.82 | 1.00 |
| PDF to PowerPoint (PPTX) | LibreOffice | 10 | 1.00 | 0.91 | 0.89 | 0.97 | 0.98 | 0.93 | 1.00 | 0.70 | 0.00 |
| PDF to HTML | Office Convert | 10 | – | – | – | 0.98 | 0.96 | 0.95 | – | 0.88 | 1.00 |
| PDF to HTML | LibreOffice | 10 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | 0.00 |
| PDF to Markdown | Office Convert | 10 | – | – | – | 0.98 | 0.98 | 0.95 | – | 0.93 | 1.00 |
| PDF to Markdown | LibreOffice | 10 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to text | Office Convert | 10 | – | – | – | 0.98 | 0.98 | 0.95 | – | – | – |
| PDF to text | LibreOffice | 10 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 10 | 1.00 | – | – | 0.98 | 0.66 | 0.95 | – | 0.88 | 1.00 |
| PDF to EPUB | LibreOffice | 10 | 1.00 | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to SVG | Office Convert | 10 | – | 0.95 | – | – | – | – | 1.00 | 0.93 | 1.00 |
| PDF to SVG | LibreOffice | 10 | – | 0.15 | – | – | – | – | 0.27 | 0.70 | 0.50 |
| PDF to PDF/A-2b | Office Convert | 10 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-2b | LibreOffice | 10 | 1.00 | 0.92 | 0.92 | 1.00 | 1.00 | 0.96 | 1.00 | 0.86 | 0.00 |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 10 files both converted: Office Convert keeps 92.6% of the text, LibreOffice 99.6%. Office Convert better on 1, LibreOffice better on 4, level on 5.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `decks/d06_wisp_photos.pdf` | LibreOffice | 73% | 100% |
| `decks/d03_ion_launch.pdf` | LibreOffice | 76% | 100% |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 10 files both converted: Office Convert keeps 98.4% of the text, LibreOffice 99.6%. Office Convert better on 0, LibreOffice better on 2, level on 8.

## PDF to HTML

**Head to head** on 10 files both converted: Office Convert keeps 97.6% of the text, LibreOffice 0.0%. Office Convert better on 10, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `decks/d10_dark_security.pdf` | LibreOffice | 100% | 0% |
| `decks/d09_gallery_tables.pdf` | LibreOffice | 100% | 0% |
| `decks/d07_slice_offsite.pdf` | LibreOffice | 100% | 0% |
| `decks/d04_retrospect_4x3.pdf` | LibreOffice | 100% | 0% |
| `decks/d03_ion_launch.pdf` | LibreOffice | 100% | 0% |
| `decks/d01_office_basics.pdf` | LibreOffice | 100% | 0% |
| `decks/d08_organic_policy.pdf` | LibreOffice | 98% | 0% |
| `decks/d02_facet_business.pdf` | LibreOffice | 97% | 0% |
| `decks/d06_wisp_photos.pdf` | LibreOffice | 92% | 0% |
| `decks/d05_integral_ops.pdf` | LibreOffice | 89% | 0% |

</details>

## PDF to Markdown

**Head to head** on 10 files both converted: Office Convert keeps 97.5% of the text, LibreOffice 0.0%. Office Convert better on 10, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `decks/d10_dark_security.pdf` | LibreOffice | 100% | 0% |
| `decks/d09_gallery_tables.pdf` | LibreOffice | 100% | 0% |
| `decks/d07_slice_offsite.pdf` | LibreOffice | 100% | 0% |
| `decks/d04_retrospect_4x3.pdf` | LibreOffice | 100% | 0% |
| `decks/d03_ion_launch.pdf` | LibreOffice | 100% | 0% |
| `decks/d01_office_basics.pdf` | LibreOffice | 100% | 0% |
| `decks/d08_organic_policy.pdf` | LibreOffice | 98% | 0% |
| `decks/d02_facet_business.pdf` | LibreOffice | 97% | 0% |
| `decks/d06_wisp_photos.pdf` | LibreOffice | 92% | 0% |
| `decks/d05_integral_ops.pdf` | LibreOffice | 87% | 0% |

</details>

## PDF to text

**Head to head** on 10 files both converted: Office Convert keeps 98.0% of the text, LibreOffice 0.0%. Office Convert better on 10, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `decks/d10_dark_security.pdf` | LibreOffice | 100% | 0% |
| `decks/d09_gallery_tables.pdf` | LibreOffice | 100% | 0% |
| `decks/d08_organic_policy.pdf` | LibreOffice | 100% | 0% |
| `decks/d07_slice_offsite.pdf` | LibreOffice | 100% | 0% |
| `decks/d04_retrospect_4x3.pdf` | LibreOffice | 100% | 0% |
| `decks/d03_ion_launch.pdf` | LibreOffice | 100% | 0% |
| `decks/d01_office_basics.pdf` | LibreOffice | 100% | 0% |
| `decks/d02_facet_business.pdf` | LibreOffice | 97% | 0% |
| `decks/d06_wisp_photos.pdf` | LibreOffice | 92% | 0% |
| `decks/d05_integral_ops.pdf` | LibreOffice | 90% | 0% |

</details>

## PDF to EPUB

**Head to head** on 10 files both converted: Office Convert keeps 97.4% of the text, LibreOffice 0.0%. Office Convert better on 10, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `decks/d10_dark_security.pdf` | LibreOffice | 100% | 0% |
| `decks/d09_gallery_tables.pdf` | LibreOffice | 100% | 0% |
| `decks/d07_slice_offsite.pdf` | LibreOffice | 100% | 0% |
| `decks/d04_retrospect_4x3.pdf` | LibreOffice | 100% | 0% |
| `decks/d03_ion_launch.pdf` | LibreOffice | 100% | 0% |
| `decks/d01_office_basics.pdf` | LibreOffice | 100% | 0% |
| `decks/d08_organic_policy.pdf` | LibreOffice | 98% | 0% |
| `decks/d02_facet_business.pdf` | LibreOffice | 97% | 0% |
| `decks/d06_wisp_photos.pdf` | LibreOffice | 92% | 0% |
| `decks/d05_integral_ops.pdf` | LibreOffice | 86% | 0% |

</details>

## PDF to SVG

**Head to head** on 10 files both converted: Office Convert keeps 99.6% of the text, LibreOffice 99.6%. Office Convert better on 0, LibreOffice better on 0, level on 10.

## PDF to PDF/A-2b

**Head to head** on 10 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 99.0%. Office Convert better on 1, LibreOffice better on 0, level on 9.
