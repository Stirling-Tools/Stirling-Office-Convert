# Office to PDF baseline, 2026-12-06

Per-file scores of Office Convert against Microsoft Office's own PDF exports, for the public corpora only. These are
the numbers future runs compare against. No source files, renders or extracted text are stored here: each row is the
scorer's metrics for one file (paths are relative to the corpus root listed in `corpora.tsv`).

## Contents

| Path | What |
|---|---|
| `main/<corpus>.jsonl` | `main` at 22c0df86 (CLI jar built from it) |
| `all-fixes/<corpus>.jsonl` | `main` plus the 75 fix branches in `all-fixes/branches.txt`, applied together (main sources only) |
| `office-ref/<app>.jsonl` | The Office reference PDFs these scores were measured against: source digest, app build, status, pages |

Corpora: `govdocs1` (threads 000-002), `govdocs1-003`, `govdocs1-004`, `poi-office` (POI test-data), `lo-qa`
(LibreOffice qa test files). `all-fixes` covers `govdocs1`, `poi-office` and the `lo-qa` .docx/.doc/.xlsx/.xls/.pptx/.ppt
subset.

Rows are the scorer's output with the output digest removed. The fields used for comparison:

- `kind`: `reference-office` rows compare against the Office PDF; `source-text` rows check extracted text only.
- `visual`: page-image similarity to the Office PDF, 0 to 1.
- `pagesIn`, `pagesOut`: page counts of the Office PDF and of ours.
- `valid`, `error`: whether a valid PDF was produced, and why not.
- `scorer`: scorer version of the row (`2026-12-05.6` or `2026-12-05.7`); `reference`: the Office build (16.0.20625).

## Medians of `visual` (reference-office rows)

| Corpus | Files | main | all-fixes |
|---|---|---|---|
| govdocs1 (000-002) | 576 | 0.8905 | 0.9005 |
| govdocs1-003 | 95 | 0.8836 | |
| govdocs1-004 | 117 | 0.8301 | |
| poi-office | 1,117 | 0.9445 | 0.9468 |
| lo-qa (all formats) | 4,596 | 0.8649 | |
| lo-qa (Office formats subset) | 3,040 | 0.9339 | 0.9396 |

## Comparing a new run

Score a new build with `fidelity.sh` as usual, then compare its `fidelity.jsonl` with the matching file here by
`(corpus, conversion, kind, file)`. Treat a change of 0.02 or more in `visual` as a real change, as `report.py` does.
Rows from a different scorer version or Office build are not comparable.

Reference caveats that keep some scores low regardless of the converter (paper sizes the reference printer lacks,
fields Word recomputes at export time such as FILENAME and DATE, fonts missing on the reference machine) are listed
in the run's findings notes.
