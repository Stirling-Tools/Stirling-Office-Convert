# Conversion test suite

Converts every file of every corpus with each engine, scores the results, and turns them into two things: a worklist
of Office Convert's weak points grouped by cause, and a comparison with other tools by conversion and by what the
source files contain. Everything is deterministic: the same outputs always give the same scores, groups and lists.

Converting, scoring, describing and rendering corpus files all run in a container with no network, a read-only root,
no capabilities and fixed CPU and memory limits. Two steps run on the host: `office_reference.py` opens sources in
Microsoft Office with macros off, and `fetch.py` hashes, copies and unpacks the archives it downloads. Private corpora
are only ever named by a digest of their path; their error messages, text and renders never leave `results/`, which is
not committed.

## The loop

```sh
sh run-all.sh m5pro office-convert libreoffice      # convert every corpus (shards in shards.txt), resumable
sh score.sh score_olmocr.py <bench_data> results/m5pro/<engine>/benchmarks-0/olmocr-score.json \
  results/m5pro/<engine>/benchmarks-0/keep/olmocr-bench results/m5pro/<engine>/benchmarks-1/keep/olmocr-bench
sh score.sh score_icdar.py <icdar dir> results/m5pro/<engine>/benchmarks-0/icdar2013-score.json \
  results/m5pro/<engine>/benchmarks-0/keep/icdar2013 results/m5pro/<engine>/benchmarks-1/keep/icdar2013
LIMIT=30 sh fid-chain.sh m5pro-fid <engine> <shard>...   # sampled fidelity run, outputs kept and scored
REFS=1 sh fid-chain.sh m5pro-ref <engine> <shard>...     # every file with an Office reference, for the regression gate
sh features.sh m5pro                                 # describe every source file once (cached)
sh photos.sh ../../docs/conversion-results m5pro,<lanes with --keep=pdf>   # side-by-side first pages, never committed
python3 report.py m5pro ../../docs/conversion-results --public   # public corpora only, for publication
python3 report.py m5pro <dir>                        # full internal worklist
```

Then, to fix something:

1. Pick a cause from `causes.md`. Its worklist rows are in `issues/<corpus>.tsv`.
2. `PER_CAUSE=6 sh triage.sh issues/all.tsv` reruns a few files per cause with the current build and writes a page
   showing each source page next to the output, under `results/triage-*/index.html`.
3. Fix Office Convert, rebuild, and rerun just the worklist, keeping the outputs, then score them:
   `FILES=issues/<corpus>.tsv OUT=results/fix1/office-convert/x sh run.sh --limit=0 --keep=<conversions>` and
   `sh fidelity.sh results/fix1/office-convert/x results/fix1/office-convert/x/fidelity.jsonl`.
4. `python3 report.py m5pro <dir> --overlay fix1 --baseline m5pro` shows every file that got better or worse, by
   measure, in `issues/changes.tsv`. `--overlay` replaces the matching rows of the full run with the rerun's, so the
   rest of the report stays whole. An overlaid file takes its fidelity from the rerun only; if the rerun was not
   scored, it has none.

`sh check.sh` runs the scorer self-tests. Run it after changing any scorer.

## What the report holds

- `README.md`: results per conversion for every engine, fidelity, benchmarks, strengths and weaknesses by source
  feature, changes against a baseline, and the largest causes.
- `causes.md`: every cause, with the files it covers, the share where other engines also fail, the source features
  its files share, examples, and the won't-fix list.
- `<corpus>.md`: one page per corpus.
- `issues/all.tsv`, `issues/<corpus>.tsv`: one row per open problem file, worst first, readable by `FILES=`.
- `issues/waived.tsv`: problems matched by `expectations.tsv`, with the reason.
- `issues/changes.tsv`: per-file changes against `--baseline`.

## Rules that keep it honest

- A score that cannot be measured is left empty, never zero: an encrypted source, fewer than 20 words, a PDF output
  longer than the 300 pages the text measure reads, a memory peak that could not be reset for the file, or a PDF/A
  output veraPDF could not check (status `unvalidated`, counted as neither converted nor failed). For PDF sources,
  text kept is measured over the first 300 pages of the source.
- Text kept counts only text a correct output would show. For Office sources that means the text runs of each
  paragraph, shared strings and inline strings, ODF content plus page headers and footers; not raw cell values,
  formulas, field codes, deleted text, fallback copies of text boxes, settings or metadata; and not text that does not
  print: Word hidden text, headers and footers no section uses (first-page ones need a title page, even ones need
  even-and-odd headers switched on), hidden sheets, rows, columns and slides, and shared strings no visible cell uses.
  Hidden text set through a style, and hidden content in OpenDocument files, is still counted.
- Words are runs of two or more letters or digits; scripts written without spaces (Chinese, Japanese, Thai, Lao, Khmer,
  Myanmar) count one character at a time, so a line break in a different place does not change the score.
- A crash, timeout or hang in a warm worker is run once more in a fresh worker, and the worker is replaced after any of
  them, so one file cannot spoil the next. The row records `retried` and `firstStatus`. The same goes for a file the
  whole runner died on.
- Every row carries the version of the measure that scored it (`measure`, and `scorer` for fidelity). `report.py`
  refuses to build a report, or compare with a baseline, from rows of different versions unless told to with
  `--allow-mixed-versions`. Bump `MEASURE_VERSION` or `SCORER_VERSION` with any change to a measure.
- Only an error Office Convert itself calls unsupported counts as unsupported; any other unexpected error is a crash.
- A cause is a deterministic group: status plus the error with numbers, paths and quoted text removed, or conversion
  plus problem. Shared features are counted, never inferred, and are labelled as features the files have in common.
- Every cause shows whether other engines fail the same files, and how often they fail overall. A high share far
  above the overall rate points at the source files or the measure.
- Changes against a baseline count only differences of at least 0.02, or between producing output and not. Times are
  reported separately because they depend on machine load.
- `expectations.tsv` is the only way to call a problem expected, and every entry needs a reason. Waived problems stay
  listed with that reason.

## Office references

`python3 office_reference.py <app>` exports every source of that app in the corpora to PDF, into
`results/office-ref/<app>/`, one PDF per source digest and an `index.jsonl` with the app build, status and page count.
It resumes, and a file that hangs the app is killed after `--timeout` seconds and recorded as a timeout. It runs on the
host, not in the container. Two backends:

- Windows Office, run from WSL: `word`, `excel` and `powerpoint`, exported through COM with macros forced off
  (`AutomationSecurity`), each file copied to `C:\oc-ref` first.
- Office for Mac: `powerpoint` only, through AppleScript. Turn macros off in Office's settings first; each file is
  copied into the app's own sandbox folder. Word for Mac rejects AppleScript `save as` from 16.70 on, and Excel is not
  wired in.

The sampled fidelity run takes 30 files per corpus and conversion (`LIMIT`, passed to the runner as `--limit`). `REFS=1`
replaces the sample with every source whose reference exported cleanly: `python3 score_fidelity.py
--reference-files=results/office-ref --corpora=corpora.tsv [--only=<corpus>,...]` writes that list (public corpora by
path, others by digest) to `results/<label>/office-refs.tsv`, and the runner converts exactly those files (`FILES=`).
`REF_CORPORA=` narrows it to some corpora. The references cover the shards `benchmarks-0`, `benchmarks-1`,
`office-public`, `lo-qa-0`, `lo-qa-1`, `govdocs1-003` and `govdocs1-004`; pass all of them for a full run. `OFFICE_REF=<dir>` reads references from another folder, mounted read-only.

## Adding a corpus

Add a line to `corpora.tsv`: id, path under the corpus root, source extensions, conversions, `public` or `internal`,
a description and `in-sample` or `held-out`: whether Office Convert was tuned against this corpus. Add the id to a shard
in `shards.txt`. Public corpora show file names; internal ones show digests and are left out of `report.py --public`.

## Adding a tool to compare against

Add rows to `engines.tsv`: the engine name, a conversion, the source extensions (or `*`), and a command where `{in}`
is the input, `{outdir}` the folder for the output, `{work}` a scratch folder and `{conversion}` the conversion. A
`version` row gives the command that prints its version. Conversions with no row are reported as unsupported for that
engine. The tool must be on the `PATH` of the image the runner uses (`IMAGE=`): build one from the default image when it
is not. Then run it like any other engine: `sh run-all.sh <label> <engine>`.

Office Convert and LibreOffice have built-in handling in `ConversionReport.java`.

## Adding a scorer

A scorer reads kept outputs and writes JSON next to the run. Benchmarks with their own ground truth follow
`score_olmocr.py` and `score_icdar.py`: run them through `score.sh` and add a `files` list, so `analysis.py` can turn
per-file failures into worklist rows. Add known-good and known-bad cases to `selftest.py` or to `score_fidelity.py
--selftest`.

## Files

| File | Role |
|---|---|
| `ConversionReport.java` | Runner: samples corpora, runs Office Convert in a warm worker JVM (a fresh one after any timeout or crash), measures time, memory and text kept |
| `lo_worker.py` | Warm LibreOffice worker, driven over UNO with the same filters as the command line |
| `svg_chromium.sh` | Renders kept SVG pages with headless Chromium for the fidelity scorer (run before `fidelity.sh`) |
| `measure.py` | Wraps a tool's process for time, CPU and memory |
| `run.sh`, `run-shard.sh`, `run-all.sh`, `status.sh` | Container launch, shard supervisor with stall recovery, progress |
| `office_reference.py` | Reference PDFs of Office sources from Microsoft Office (Windows over WSL, or PowerPoint for Mac), stored by digest and app build |
| `score_fidelity.py`, `fidelity.sh`, `fid-chain.sh` | Render, layout, text order, page, image and link fidelity of kept outputs |
| `score_olmocr.py`, `score_icdar.py`, `score.sh` | Benchmark scorers |
| `features.py`, `features.sh` | Source-file feature tags |
| `analysis.py` | Problems, waivers, causes, shared features, baseline changes, strengths |
| `report.py` | Markdown pages and worklists |
| `triage.py`, `triage.sh` | Side-by-side pages for a worklist |
| `photos.py`, `photos.sh` | Example images for the report: reference, Office Convert and another engine, page 1 |
| `compare.py`, `gate.sh`, `tiers/` | Regression gate: compares a run against a baseline, quick and full file tiers |
| `fetch.py`, `corpora-sources.tsv` | Fetches public corpora from their pinned original sources |
| `corpora.tsv`, `shards.txt`, `engines.tsv`, `expectations.tsv` | Configuration |
| `selftest.py`, `check.sh` | Scorer and analysis self-tests |

## Third-party code

`score_olmocr.py` ports the test checks of olmOCR-Bench (github.com/allenai/olmocr, Apache License 2.0) to the Python
standard library. The benchmark data is not included; download it separately and pass its folder to the scorer.

## Regression gate

`gate.sh` converts a tier of files with a build, scores them against the Office references and compares the result
with a baseline run of the same tier:

```sh
sh gate.sh <main jar> quick results/gate-main                          # baseline: run and score, no comparison
sh gate.sh <branch jar> quick results/gate-fix results/gate-main      # candidate, compared with the baseline
python3 compare.py --baseline results/gate-main --candidate results/gate-fix --files results/gate-fix/tier.tsv \
  --allow exceptions.tsv                                               # recheck with accepted exceptions
```

It needs the Office references under `results/office-ref/`, or the folder `OFFICE_REF` names; the full tier and the
scoring both read that one folder. Each run needs a fresh output folder: the gate refuses one that already holds a
run, since the runner and the scorer would resume it rather than run the new build. To accept a change once the runs
exist, rerun `compare.py` on the two folders with an exceptions file, as in the last line above; `ALLOW` sets one for
a fresh gate run. Exit 0 passes, 1 is a regression, 2 means the two runs cannot be compared (different scorer versions
or Office references, a baseline with none of the tier's files, or a bad exceptions file) and 3 a run or scoring
failure. `CPUS`, `MEM`, `WORKERS`, `THRESHOLD` and `LABEL` pass through. Make the baseline with the same scorer as the
candidate, simplest by running both through `gate.sh` from the same checkout.

Tiers are `FILES=` worklists (corpus, conversion, file, why):

- `tiers/quick.tsv`: about 300 public files with an Office reference. Every file named in the validation notes of
  PRs #212-#229 (`tiers/pinned.tsv`, built by `python3 tiers/build.py pinned`), then a sample taking the files with
  the smallest SHA-256 of their key from each corpus and extension in turn. Rebuild with `python3 tiers/build.py quick`.
- `full`: every file with an Office reference, built from `results/office-ref/*/index.jsonl` at run time by
  `python3 tiers/build.py full`.

`compare.py` does the comparison and can be run on its own over any runs, run folders, `fidelity.jsonl` or
`files.jsonl` files (a `fidelity.jsonl` brings its sibling `files.jsonl` for status):

```sh
python3 compare.py --baseline results/a/fidelity.jsonl results/b/fidelity.jsonl --candidate results/fix \
  --files tiers/quick.tsv --allow exceptions.tsv --tsv changes.tsv
```

Rows are matched by corpus, conversion and file. Per corpus it shows the median visual score before and after, files
up or down by at least `--threshold` (0.02), status changes, new failures and timeouts, and page count changes with
the reference page count. The gate fails on a file down by the threshold, a status going from ok to anything else, a
page count moving away from the reference, a scored file losing its score, or a file in `--files` missing from the
candidate, whether or not the baseline has it. It refuses rows of different scorer versions, or scored against
different Office reference builds, unless given `--allow-mixed-versions`, and a `--files` list the baseline holds none
of. The exceptions file has one accepted change per line: corpus, conversion, file, change (`down`, `ok->non-ok`,
`missing`, `unscored`, `pages away`) and reason, with `*` patterns allowed in the first four and the reason required.
Accepted changes stay listed with their reason, and entries that matched nothing are reported.

## Getting the corpora

`corpora-sources.tsv` says where every corpus in `corpora.tsv` comes from: a git repository pinned to a commit, a
Hugging Face dataset pinned to a revision, or an archive pinned by sha256, with the regex that picks files, how member
paths map to the folder (`strip=N`, `flat`, `suffix=`, `every=N` for every Nth file by sorted name), the licence as
the source states it ("unverified" where no licence text was read) and a `tree_sha256` of the resulting folder. Rows
of kind `none` are corpora that cannot be fetched: generated, internal, or not on the machine that wrote the file.

```sh
python3 fetch.py                       # fetch every missing corpus into ~/corpus
python3 fetch.py --root /data/c lo-qa  # one corpus (or source) into another root
python3 fetch.py --verify              # check existing folders against tree_sha256, fetch nothing
python3 fetch.py --list                # sources, licences, and corpora with no source row
```

Git sources are fetched shallow at the pinned commit with blobs on demand, and only the picked files are checked out.
Archives go to `_dl/` and are checked against their sha256 before anything is extracted; members with absolute paths
or `..` are refused and links are skipped. Each folder is built under `_x/` and moved into place only when its file count and
`tree_sha256` match, so an interrupted run leaves no half-built corpus and simply resumes. A folder that already
exists is checked, not refetched (`--force` rebuilds it). The tree digest is the sha256 of the sorted
`path<TAB>sha256` lines of every file. Fetching runs on the host: it lists, hashes, copies and unpacks archive members,
but never opens a corpus file as a document.
