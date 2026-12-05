# olmocr

[All results](README.md) · machine `m5pro`

**Source:** olmOCR-Bench sample PDFs (allenai)  
**Files:** 188  
**File names:** published  
**To investigate:** [112 files](issues/olmocr.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.0% | 668 ms | 972 ms | 1.4 s | 130 MB | 194 MB | 1 |
| PDF to Word (DOCX) | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 98.0% | 215 ms | 616 ms | 190 ms | 150 MB | 191 MB | 4 |
| PDF to PowerPoint (PPTX) | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.8% | 719 ms | 1.1 s | 1.5 s | 140 MB | 204 MB | 1 |
| PDF to PowerPoint (PPTX) | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.9% | 215 ms | 467 ms | 177 ms | 142 MB | 168 MB | 4 |
| PDF to Excel (XLSX) | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 93.1% | 519 ms | 717 ms | 1.0 s | 118 MB | 150 MB | 2 |
| PDF to Excel (XLSX) | LibreOffice | 188 | not supported | | | | | | | | | | |
| PDF to CSV | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 34.9% | 520 ms | 671 ms | 1.0 s | 117 MB | 151 MB | 2 |
| PDF to CSV | LibreOffice | 188 | not supported | | | | | | | | | | |
| PDF to HTML | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.4% | 622 ms | 1.0 s | 1.3 s | 129 MB | 189 MB | 1 |
| PDF to HTML | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 265 ms | 525 ms | 232 ms | 149 MB | 194 MB | 3 |
| PDF to Markdown | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.7% | 620 ms | 971 ms | 1.3 s | 128 MB | 198 MB | 2 |
| PDF to Markdown | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 166 ms | 365 ms | 152 ms | 141 MB | 167 MB | 5 |
| PDF to text | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.4% | 574 ms | 870 ms | 1.2 s | 126 MB | 171 MB | 2 |
| PDF to text | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 167 ms | 369 ms | 153 ms | 141 MB | 167 MB | 5 |
| PDF to EPUB | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 97.4% | 766 ms | 1.0 s | 1.6 s | 143 MB | 208 MB | 1 |
| PDF to EPUB | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 0.0% | 218 ms | 622 ms | 206 ms | 157 MB | 199 MB | 3 |
| PDF to SVG | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 75.7% | 367 ms | 667 ms | 728 ms | 118 MB | 151 MB | 2 |
| PDF to SVG | LibreOffice | 188 | 96.3% | 96.3% | 3.7% | 0.0% | 97.9% | 214 ms | 468 ms | 171 ms | 141 MB | 180 MB | 4 |
| PDF to PDF/A-2b | Office Convert | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 100.0% | 416 ms | 570 ms | 792 ms | 112 MB | 135 MB | 2 |
| PDF to PDF/A-2b | LibreOffice | 188 | 100.0% | 100.0% | 0.0% | 0.0% | 98.1% | 169 ms | 574 ms | 165 ms | 141 MB | 197 MB | 4 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.74 | 0.73 | 0.98 | 0.99 | 0.91 | 0.92 | 0.74 | 1.00 |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.52 | 0.76 | 0.88 | 0.94 | 0.79 | 1.00 | 0.81 | 0.00 |
| PDF to PowerPoint (PPTX) | Office Convert | 30 | 1.00 | 0.86 | 0.80 | 0.95 | 0.98 | 0.91 | 1.00 | 0.85 | 1.00 |
| PDF to PowerPoint (PPTX) | LibreOffice | 30 | 1.00 | 0.80 | 0.90 | 0.96 | 0.97 | 0.90 | 1.00 | 0.82 | 0.00 |
| PDF to Excel (XLSX) | Office Convert | 30 | 1.00 | – | – | 0.93 | 0.89 | 0.78 | – | 0.00 | 0.00 |
| PDF to CSV | Office Convert | 30 | – | – | – | 0.35 | 0.81 | 0.28 | – | – | – |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.98 | 0.97 | 0.85 | – | 0.77 | 1.00 |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | 0.00 |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.98 | 0.99 | 0.87 | – | 0.78 | 1.00 |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to text | Office Convert | 30 | – | – | – | 0.99 | 0.99 | 0.88 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |
| PDF to EPUB | Office Convert | 30 | 1.00 | – | – | 0.98 | 0.90 | 0.85 | – | 0.86 | 1.00 |
| PDF to EPUB | LibreOffice | 30 | 1.00 | – | – | 0.00 | 0.11 | 0.00 | – | 0.00 | 0.00 |
| PDF to SVG | Office Convert | 30 | – | 0.75 | – | – | – | – | 1.00 | 0.85 | 1.00 |
| PDF to SVG | LibreOffice | 30 | – | 0.74 | – | – | – | – | 1.00 | 0.82 | 0.50 |
| PDF to PDF/A-2b | Office Convert | 30 | 1.00 | 0.99 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 | 1.00 |
| PDF to PDF/A-2b | LibreOffice | 30 | 1.00 | 0.93 | 0.93 | 0.98 | 0.98 | 0.92 | 1.00 | 0.94 | 0.00 |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 171 files both converted: Office Convert keeps 97.0% of the text, LibreOffice 98.0%. Office Convert better on 1, LibreOffice better on 10, level on 160.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 0% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | ok | 0% |  |
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |

</details>

## PDF to PowerPoint (PPTX)

**Head to head** on 171 files both converted: Office Convert keeps 97.8% of the text, LibreOffice 97.9%. Office Convert better on 1, LibreOffice better on 2, level on 168.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |

</details>

## PDF to Excel (XLSX)

Only one engine converts this.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |
| `7772a40a9b783abb88fe1a47252b09c40e0e_pg6.pdf` | ok | 44% |  |

</details>

## PDF to CSV

Only one engine converts this.

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `0091c5b23fe54b3a7cbe5b0b8c26057b7d70_pg3_pg1.pdf` | ok | 0% |  |
| `2d0e0586cd437f8741b3e8280d2f5e43fcbc_pg373.pdf` | ok | 0% |  |
| `2d932ac96ad0d8ccf81a56bd105fa18fdcbb_pg7.pdf` | ok | 0% |  |
| `3a91fad8184c20e498f8b76585554783fa3b_pg2_pg1.pdf` | ok | 0% |  |
| `4705915137b1295c5750cdaf91e48e23c7b7_pg3_pg1.pdf` | ok | 0% |  |
| `48e07fcf190fed55430edcaea69b5888bb4a_pg1.pdf` | ok | 0% |  |
| `529eeb84602e4fba7df7a4b127af6c830f97_pg12.pdf` | ok | 0% |  |
| `53d3f304da5d1943dd4f650937f7cdbfda90_pg3.pdf` | ok | 0% |  |
| `587a1f5a89db9e04752baea0b4f94a364b7a_pg7_pg1.pdf` | ok | 0% |  |
| `5fd60eb18fec22bca5781bf1df90d601f0c6_pg15_pg1.pdf` | ok | 0% |  |

</details>

## PDF to HTML

**Head to head** on 171 files both converted: Office Convert keeps 97.4% of the text, LibreOffice 0.0%. Office Convert better on 171, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `f828606a3bb8b458fe49a4b6d79b3554961b_pg1.pdf` | LibreOffice | 100% | 0% |
| `f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `de5a70a52f98b51f94ad02dda266d1a1e2b6_pg2.pdf` | LibreOffice | 100% | 0% |
| `dcd0c8dfb52dfe721964b1561e3d2edcac6c_pg6_pg1.pdf` | LibreOffice | 100% | 0% |
| `db0e321589308f619361cd10ea9dbfbe2832_pg1.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |

</details>

## PDF to Markdown

**Head to head** on 171 files both converted: Office Convert keeps 97.7% of the text, LibreOffice 0.0%. Office Convert better on 171, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `fa18a15c1dbbfcb71b1f1ea1b8f116e24b8a_pg2_pg1.pdf` | LibreOffice | 100% | 0% |
| `f828606a3bb8b458fe49a4b6d79b3554961b_pg1.pdf` | LibreOffice | 100% | 0% |
| `f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `e79bd5294680f89f222a69f37e5b2059cc40_pg166.pdf` | LibreOffice | 100% | 0% |
| `de5a70a52f98b51f94ad02dda266d1a1e2b6_pg2.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |

</details>

## PDF to text

**Head to head** on 171 files both converted: Office Convert keeps 97.4% of the text, LibreOffice 0.0%. Office Convert better on 171, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `fa18a15c1dbbfcb71b1f1ea1b8f116e24b8a_pg2_pg1.pdf` | LibreOffice | 100% | 0% |
| `f86995c31dc26c1805d2ba57b3695f4730df_pg3_pg1.pdf` | LibreOffice | 100% | 0% |
| `f828606a3bb8b458fe49a4b6d79b3554961b_pg1.pdf` | LibreOffice | 100% | 0% |
| `f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `e82a04c638821610957e5dae68f92e48b992_pg5.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |
| `008d1dbe3c5a5fd2bac6e4f29acc45e711aa_pg8_pg1.pdf` | ok | 35% |  |
| `3c0b540d8dab2598af4386b4034c2021f46b_pg4_pg1.pdf` | ok | 48% |  |

</details>

## PDF to EPUB

**Head to head** on 171 files both converted: Office Convert keeps 97.4% of the text, LibreOffice 0.0%. Office Convert better on 171, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `de5a70a52f98b51f94ad02dda266d1a1e2b6_pg2.pdf` | LibreOffice | 100% | 0% |
| `dcd0c8dfb52dfe721964b1561e3d2edcac6c_pg6_pg1.pdf` | LibreOffice | 100% | 0% |
| `db0e321589308f619361cd10ea9dbfbe2832_pg1.pdf` | LibreOffice | 100% | 0% |
| `dad8f9b89cc34aaf426b9490d472bb308a30_pg29.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |

</details>

## PDF to SVG

**Head to head** on 164 files both converted: Office Convert keeps 77.9% of the text, LibreOffice 97.9%. Office Convert better on 2, LibreOffice better on 94, level on 68.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `9921f236dc953b145dc2ff6bd7670c422212_pg349.pdf` | LibreOffice | 99% | 0% |
| `a70c1fc81feccfd878dabffd3dc5617b584c_pg5.pdf` | LibreOffice | 1% | 100% |
| `529eeb84602e4fba7df7a4b127af6c830f97_pg12.pdf` | LibreOffice | 3% | 99% |
| `23dc9c0db39d1b6c519a8fa31c672ff41aac_pg3_pg1.pdf` | LibreOffice | 4% | 99% |
| `451680975a5b0e832d8fc8650189083384ce_pg10_pg1.pdf` | LibreOffice | 5% | 98% |
| `0b100ba02aedbdb366a79ac387b4d6bf1774_pg4.pdf` | LibreOffice | 8% | 100% |
| `0cda549ca8e0f36b6fbb414b9f19d580daa7_pg4.pdf` | LibreOffice | 8% | 99% |
| `7772a40a9b783abb88fe1a47252b09c40e0e_pg6.pdf` | LibreOffice | 10% | 99% |
| `a45ce384707785ce86e301682e1bae0e34b5_pg7_pg1.pdf` | LibreOffice | 11% | 100% |
| `83f40aac04a692b7aacbd813cf4da85354c8_pg26_pg1.pdf` | LibreOffice | 12% | 100% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `e247cacc054302c938c36a4357f861b56ce7_pg2_pg1.pdf` | ok | 0% |  |
| `a70c1fc81feccfd878dabffd3dc5617b584c_pg5.pdf` | ok | 1% |  |
| `e901b47f7c6c4196c3fc477e48c36d555537_pg4_pg1.pdf` | ok | 3% |  |
| `529eeb84602e4fba7df7a4b127af6c830f97_pg12.pdf` | ok | 3% |  |
| `23dc9c0db39d1b6c519a8fa31c672ff41aac_pg3_pg1.pdf` | ok | 4% |  |
| `451680975a5b0e832d8fc8650189083384ce_pg10_pg1.pdf` | ok | 5% |  |
| `0b100ba02aedbdb366a79ac387b4d6bf1774_pg4.pdf` | ok | 8% |  |
| `0cda549ca8e0f36b6fbb414b9f19d580daa7_pg4.pdf` | ok | 8% |  |
| `f5e5d540d2d21fb259a00bbbfbed7abacdf2_pg12.pdf` | ok | 9% |  |
| `7772a40a9b783abb88fe1a47252b09c40e0e_pg6.pdf` | ok | 10% |  |

</details>

## PDF to PDF/A-2b

**Head to head** on 171 files both converted: Office Convert keeps 100.0% of the text, LibreOffice 98.1%. Office Convert better on 24, LibreOffice better on 0, level on 147.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `0091c5b23fe54b3a7cbe5b0b8c26057b7d70_pg3_pg1.pdf` | LibreOffice | 100% | 22% |
| `26076dc369efd78b3087643cc7153509bd18_pg3_pg1.pdf` | LibreOffice | 100% | 34% |
| `371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | LibreOffice | 100% | 74% |

</details>
