# olmocr-bench

[All results](README.md) · machine `m5pro`

**Source:** olmOCR-Bench (allenai, ODC-BY-1.0): 1,403 single pages with 7,000 pass/fail tests  
**Files:** 1403  
**File names:** published  
**To investigate:** [957 files](issues/olmocr-bench.tsv)

| Conversion | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | Memory p50 | Memory p95 | Pages/s |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 1403 | 100.0% | 100.0% | 0.0% | 0.0% | 91.9% | 674 ms | 1.0 s | 1.5 s | 135 MB | 270 MB | 1 |
| PDF to Word (DOCX) | LibreOffice | 1403 | 99.9% | 99.9% | 0.0% | 0.1% | 93.2% | 227 ms | 806 ms | 211 ms | 152 MB | 230 MB | 3 |
| PDF to HTML | Office Convert | 1403 | 100.0% | 100.0% | 0.0% | 0.0% | 91.8% | 672 ms | 974 ms | 1.5 s | 134 MB | 271 MB | 1 |
| PDF to HTML | LibreOffice | 1403 | 99.9% | 99.9% | 0.0% | 0.1% | 0.0% | 235 ms | 704 ms | 216 ms | 152 MB | 220 MB | 3 |
| PDF to Markdown | Office Convert | 1403 | 100.0% | 100.0% | 0.0% | 0.0% | 92.4% | 669 ms | 972 ms | 1.5 s | 134 MB | 264 MB | 1 |
| PDF to Markdown | LibreOffice | 1403 | 99.9% | 99.9% | 0.0% | 0.1% | 0.0% | 176 ms | 526 ms | 165 ms | 142 MB | 183 MB | 3 |
| PDF to text | Office Convert | 1403 | 100.0% | 100.0% | 0.0% | 0.0% | 94.1% | 623 ms | 872 ms | 1.4 s | 130 MB | 192 MB | 2 |
| PDF to text | LibreOffice | 1403 | 99.9% | 99.9% | 0.0% | 0.1% | 0.0% | 176 ms | 458 ms | 136 ms | 142 MB | 184 MB | 4 |

**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured. **Time**, **CPU** and **Memory** are per file over converted files. Each file is converted by a fresh
process, so times include process start-up, and memory is the process's peak resident set size. **Head to head**
compares text kept on the files every engine converted, counting a win when one engine keeps at least 2 points more.

## Fidelity

| Conversion | Engine | Scored | Valid | Visual | Layout | Text recall | Text precision | Order | Pages | Images | Links |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| PDF to Word (DOCX) | Office Convert | 30 | 1.00 | 0.64 | 0.45 | 0.84 | 0.91 | 0.74 | 0.90 | 0.74 | 0.17 |
| PDF to Word (DOCX) | LibreOffice | 30 | 1.00 | 0.55 | 0.75 | 0.82 | 0.93 | 0.67 | 1.00 | 0.71 | 0.00 |
| PDF to HTML | Office Convert | 30 | – | – | – | 0.85 | 0.90 | 0.75 | – | 0.74 | 0.17 |
| PDF to HTML | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 1.00 | 0.00 |
| PDF to Markdown | Office Convert | 30 | – | – | – | 0.86 | 0.91 | 0.76 | – | 0.74 | 0.17 |
| PDF to Markdown | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | 0.00 | 0.00 |
| PDF to text | Office Convert | 30 | – | – | – | 0.90 | 0.90 | 0.81 | – | – | – |
| PDF to text | LibreOffice | 30 | – | – | – | 0.00 | 0.00 | 0.00 | – | – | – |

See [how fidelity is scored](README.md#fidelity).

## PDF to Word (DOCX)

**Head to head** on 1205 files both converted: Office Convert keeps 91.9% of the text, LibreOffice 93.2%. Office Convert better on 41, LibreOffice better on 150, level on 1014.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `tables/fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 0% | 100% |
| `headers_footers/8e9534831a9bffe85686f6c4f18d23fe1b08f1cd_page_21.pdf` | LibreOffice | 100% | 0% |
| `old_scans_math/2_pg189.pdf` | LibreOffice | 0% | 98% |
| `old_scans_math/2_pg238.pdf` | LibreOffice | 0% | 98% |
| `headers_footers/fe8c6edb71bea08b67e7f8cdca813a0bbba04e6e_page_3.pdf` | LibreOffice | 5% | 100% |
| `old_scans_math/2_pg65.pdf` | LibreOffice | 0% | 90% |
| `arxiv_math/2503.09528_pg16.pdf` | LibreOffice | 88% | 0% |
| `headers_footers/36456b9633b5673928677897b94734c9f50663f9_page_9.pdf` | LibreOffice | 23% | 100% |
| `headers_footers/7f1e2bb730f139f2f56c09f6e2fbdbafba2ac454_page_1.pdf` | LibreOffice | 90% | 16% |
| `multi_column/0925342e1efabb7957efa34203f65d3cbc4d_page_9_pg1.pdf` | LibreOffice | 28% | 99% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `old_scans_math/2_pg189.pdf` | ok | 0% |  |
| `old_scans_math/2_pg238.pdf` | ok | 0% |  |
| `old_scans_math/2_pg65.pdf` | ok | 0% |  |
| `tables/fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | ok | 0% |  |
| `headers_footers/fe8c6edb71bea08b67e7f8cdca813a0bbba04e6e_page_3.pdf` | ok | 5% |  |
| `multi_column/0d7f2cbc54e1b8e58b42a867c3f7620bcd29_page_9_pg1.pdf` | ok | 17% |  |
| `arxiv_math/2503.09472_pg15.pdf` | ok | 18% |  |
| `arxiv_math/2503.07373_pg21.pdf` | ok | 20% |  |
| `tables/371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |
| `headers_footers/36456b9633b5673928677897b94734c9f50663f9_page_9.pdf` | ok | 23% |  |

</details>

## PDF to HTML

**Head to head** on 1205 files both converted: Office Convert keeps 91.8% of the text, LibreOffice 0.0%. Office Convert better on 1202, LibreOffice better on 0, level on 3.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `tables/ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `tables/fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f828606a3bb8b458fe49a4b6d79b3554961b_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `tables/ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/de5a70a52f98b51f94ad02dda266d1a1e2b6_pg2.pdf` | LibreOffice | 100% | 0% |
| `tables/dcd0c8dfb52dfe721964b1561e3d2edcac6c_pg6_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/db0e321589308f619361cd10ea9dbfbe2832_pg1.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `old_scans_math/2_pg189.pdf` | ok | 0% |  |
| `old_scans_math/2_pg238.pdf` | ok | 0% |  |
| `old_scans_math/2_pg65.pdf` | ok | 0% |  |
| `headers_footers/fe8c6edb71bea08b67e7f8cdca813a0bbba04e6e_page_3.pdf` | ok | 5% |  |
| `arxiv_math/2503.09472_pg15.pdf` | ok | 18% |  |
| `arxiv_math/2503.07373_pg21.pdf` | ok | 20% |  |
| `tables/371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |
| `headers_footers/36456b9633b5673928677897b94734c9f50663f9_page_9.pdf` | ok | 23% |  |
| `headers_footers/077c9c1f4595af86a2efb0f5b4209350fea8a9b6_page_2_processed.pdf` | ok | 26% |  |
| `multi_column/0925342e1efabb7957efa34203f65d3cbc4d_page_9_pg1.pdf` | ok | 28% |  |

</details>

## PDF to Markdown

**Head to head** on 1205 files both converted: Office Convert keeps 92.4% of the text, LibreOffice 0.0%. Office Convert better on 1205, LibreOffice better on 0, level on 0.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `tables/ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `tables/fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/fa18a15c1dbbfcb71b1f1ea1b8f116e24b8a_pg2_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f828606a3bb8b458fe49a4b6d79b3554961b_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `tables/ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/e79bd5294680f89f222a69f37e5b2059cc40_pg166.pdf` | LibreOffice | 100% | 0% |
| `tables/de5a70a52f98b51f94ad02dda266d1a1e2b6_pg2.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `old_scans_math/2_pg65.pdf` | ok | 3% |  |
| `old_scans_math/2_pg238.pdf` | ok | 4% |  |
| `headers_footers/fe8c6edb71bea08b67e7f8cdca813a0bbba04e6e_page_3.pdf` | ok | 8% |  |
| `old_scans_math/2_pg189.pdf` | ok | 9% |  |
| `arxiv_math/2503.09472_pg15.pdf` | ok | 18% |  |
| `tables/371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |
| `arxiv_math/2503.07373_pg21.pdf` | ok | 20% |  |
| `headers_footers/36456b9633b5673928677897b94734c9f50663f9_page_9.pdf` | ok | 23% |  |
| `multi_column/0925342e1efabb7957efa34203f65d3cbc4d_page_9_pg1.pdf` | ok | 28% |  |
| `headers_footers/2922a0d2d1542d959a34d3f566779606b56b7bd7_page_6.pdf` | ok | 34% |  |

</details>

## PDF to text

**Head to head** on 1205 files both converted: Office Convert keeps 94.1% of the text, LibreOffice 0.0%. Office Convert better on 1202, LibreOffice better on 0, level on 3.

<details><summary>Biggest differences</summary>

| File | Engine | Office Convert text kept | Other text kept |
|---|---|---:|---:|
| `tables/ff19f6fe9ce187ea79f84df52004534e6ff7_pg4.pdf` | LibreOffice | 100% | 0% |
| `tables/fbeb6edcf6ad16adbd2a27b54da0c1771389_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/fa18a15c1dbbfcb71b1f1ea1b8f116e24b8a_pg2_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f86995c31dc26c1805d2ba57b3695f4730df_pg3_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f828606a3bb8b458fe49a4b6d79b3554961b_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f30f3060d2238d7e729f12cd2ebbf7772d4f_pg11_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f1d0fbf590b8cdd454e5d4c2485c575ad519_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/f1774abde9c6d1cae0f05bb2c6992e9cca85_pg4.pdf` | LibreOffice | 100% | 0% |
| `tables/ecd3e9285bbb0e2acb8d86ad0714c2093933_pg13_pg1.pdf` | LibreOffice | 100% | 0% |
| `tables/e82a04c638821610957e5dae68f92e48b992_pg5.pdf` | LibreOffice | 100% | 0% |

</details>

<details><summary>Weakest files: Office Convert</summary>

| File | Status | Text kept | Note |
|---|---|---:|---|
| `old_scans_math/2_pg189.pdf` | ok | 0% |  |
| `old_scans_math/2_pg238.pdf` | ok | 0% |  |
| `old_scans_math/2_pg65.pdf` | ok | 0% |  |
| `headers_footers/fe8c6edb71bea08b67e7f8cdca813a0bbba04e6e_page_3.pdf` | ok | 5% |  |
| `arxiv_math/2503.06167_pg12.pdf` | ok | 15% |  |
| `tables/371cfed48826fdffb18d9e1d5a9010ab0ccf_pg10_pg1.pdf` | ok | 20% |  |
| `arxiv_math/2503.09284_pg29.pdf` | ok | 20% |  |
| `multi_column/0097571b436308f563a5808d45d0232255a2_page_6_pg1.pdf` | ok | 21% |  |
| `arxiv_math/2503.05437_pg6.pdf` | ok | 22% |  |
| `headers_footers/36456b9633b5673928677897b94734c9f50663f9_page_9.pdf` | ok | 23% |  |

</details>
