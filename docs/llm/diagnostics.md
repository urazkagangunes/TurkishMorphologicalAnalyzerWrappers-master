# Reproducing the error analysis

The [manuscript discussion](error-analysis.md) draws on the [seven archived tables](archive/errors/) and the [separate audit of recovered MorTur output](mortur-audit.md). The current Java reports contain additional evidence that the historical workbooks did not retain. Keep the two sets of results separate. The commands below run from the repository root and make no inference or analyzer requests.

## Rebuild the historical tables

Use Python 3 with the standard library and a new output directory. Keep [archive_errors.py](archive_errors.py) and [archive_tables.py](archive_tables.py) together. Check out the full repository data at the same revision as the script.

```sh
python -B docs/llm/archive_errors.py target/new-error-check
git diff --no-index --ignore-cr-at-eol docs/llm/archive/errors target/new-error-check
```

The comparison should produce no differences. The script reads the populated worksheet rows in `Resources/Tests/cases3.xlsx`. The case identifier combines sheet name and physical row, starting at one. The join uses the sheet and exact case title. Duplicate case titles in the benchmark, conflicting repeated outcomes or mismatched case sets stop the audit.

### Analyzer workbooks

* [classical.tsv](archive/errors/classical.tsv) crosses each stored pass flag with the presence of a displayed expression. The four counts sum to `n`. The six full columns come from `full-2026.xlsx`. The script checks the MorTur column against `dilbaz-mortur-deneme3-full-2026.xlsx`. The ITU column comes from `dilbaz-zemberek-itu-(IS_OA - IS_SD removed)-2026.xlsx` and covers only 3,870 rows. Use the [matched ITU comparison](archive/itu-matched.tsv) for comparisons involving ITU.
* [matched-examples.tsv](archive/errors/matched-examples.tsv) includes the first physical row in every group and six additional cases chosen to inspect specific forms. They are `IS_UU:8`, `IS_BI_SI:2`, `IS_UD:3`, `F_SD:21`, `F_GUD:282` and `F_GUD:585`. The script emits each available system for the same IDs. This is an illustrative selection.
* [mortur-markers.tsv](archive/errors/mortur-markers.tsv) lists failed cases with a reference and a brace in the first displayed MorTur stem. The probe removes braced blocks from the stem before the first `<` and compares the result literally to the reference. It leaves the stored decision intact.

The first prefix is a diagnostic approximation. The archive preserves only the first display and sometimes a candidate count. The prefix rules split Dilbaz, Zemberek and ITU at `+`, TRMorph at `<` and MorTur at `<` and then `{`. For GoogleAnalyzer the script removes leading parentheses and takes the text before `[`, falling back to the first space or plus sign. For SakOffline it reads the first quoted string, splits at a bracket, plus or hyphen and decodes escaped UTF-8 bytes. The normalized preview trims whitespace, applies NFC and lowercases with Turkish I handling. A displayed prefix can differ from the lemma returned through an API. For example, Zemberek exposes a separate lemma list.

`fail_shorter_prefix` counts failures whose nonempty first prefix is an exact proper prefix of the reference. `mortur_shorter_with_state` adds the requirement that the displayed MorTur expression contain `<STATE>`. These flags overlap the pass/display counts. They cannot identify a unique linguistic cause or recover the unshown candidates.

### Historical Llama and word lists

The [Section 4.3 audit](wordlist-origin.md) traces the source workbook, the
three later entries and the distinct spellings with archived state paths.
Use its [log counts](archive/wordlist/logs.tsv) for the February input scope.
The overlap analysis below uses the lists as they stand today.

[llama-patterns.tsv](archive/errors/llama-patterns.tsv) encodes zero-, one- and few-shot expression presence in that order. A `Y` indicates an expression and an `N` a blank cell. The four zero-shot batch workbooks and the one- and few-shot workbooks under `Resources/Tests/llama-parse-*.xlsx` must each yield the same 28,886 IDs after merging matching batch duplicates. Physical row one is absent in each of the 14 groups. The audit excludes these missing inputs from the historical comparison and makes no claim about their responses. [llama-examples.tsv](archive/errors/llama-examples.tsv) contains the first observed case per category and pattern. To compare zero-shot to few-shot, sum `NNY` and `NYY` for gains, then `YNN` and `YYN` for losses within each scope.

[word-list-overlap.tsv](archive/errors/word-list-overlap.tsv) joins exact distinct trimmed strings in `Datas/F_VERB` and `Datas/IS_NOUN_ADJ` to the corresponding `Outputs/DilbazWrapper_*.txt` records and the selected unparsed files under `Results/`. Each row identifies the chosen log. Logged strings are partitioned by the presence of a saved Dilbaz candidate, a recorded zero count or a missing record. [word-list-examples.tsv](archive/errors/word-list-examples.tsv) preserves input and log multiplicities for four selected forms per list and identifies every missing Dilbaz record. A negative log alone cannot recover other systems' positive expressions or distinguish technical failures from empty analyses.

## Read current benchmark reports

Completed `--run`, `--analyzer` and `--suite` jobs include the diagnostic tables automatically. For existing completed benchmark journals, use a new report folder and substitute the saved run paths. The narrower `--score` command exports metrics only.

```sh
mvn compile exec:java "-Dexec.args=--tables runs/diagnostic-report runs/dilbaz runs/qwen-one-b"
```

**ErrorSummary** counts one outcome per committed input and system in each group, in `ALL` and in `WITHOUT_IS_OA`. The outcome counts sum to the scope denominator. The original [benchmark predicate](scoring.md) independently determines `benchmark_failed` and `failed_pct`. A placeholder in a nonempty array could satisfy the historical coverage predicate. [New analyzer checks](analyzer-evidence.md) reject invalid slots before scoring. Read the following rules in priority order.

| Outcome | Observable condition |
| --- | --- |
| ABSTENTION | The LLM explicitly abstained in a valid response. |
| FORMAT_ERROR | Truncation, invalid JSON, rejected schema or invalid expression. The status retains the specific reason. |
| SOURCE_MISSING | The offline Sak source lacks a record for this spelling. |
| EXPLICIT_UNKNOWN | The analyzer returned an explicit unknown marker. |
| NO_ANALYSIS | No usable candidate remains and neither of the preceding conditions applies. |
| COVERED | A usable candidate exists in IS_OA, IS_CA or IS_BILES. These groups have no reference root. |
| REPRESENTATION_MISMATCH | A normalized full root matches but the original predicate fails. Normalization uses trimming, NFC and Turkish lowercasing. |
| FIRST_MATCH | The original predicate passes and the first root matches after normalization. |
| ALTERNATIVE_CANDIDATE | The original predicate passes and the first normalized full match is in a later slot. |
| TOLERANCE_ONLY | The original predicate passes without any normalized full match. IS_BI_SI also accepts the reference minus its last two characters. |
| ROOT_UNAVAILABLE | No match was found and at least one nonblank expression lacks an extracted root. |
| ROOT_MISMATCH | All usable candidates have roots and none satisfies either test. |

Two additional columns may overlap the outcomes. `later_normalized_match` counts a first normalized match after position one. `marker_review` flags any MorTur expression containing an opening brace before its first tag. Neither column changes the score. No automatic diagnosis establishes lexicon absence, feature correctness, valid alternative analyses or disambiguation accuracy.

**MatchedCases** includes the earliest input per category for each observed outcome and status combination across systems, the first marked expression and the first disagreements on pass or coverage. All systems appear for each selected ID. **casediagnostics.tsv** provides the same fields for every case and system. This full file stays outside Excel. Long Excel strings are shortened with a pointer to the TSV. The TSV escapes tabs and line breaks. For the original payload consult the indicated one-based `prediction_line` in that system's `predictions.jsonl`.

Candidate positions start at one and retain the original order. The evidence fields prefer the first normalized match, then the first original match, an expression with a missing root, a marked expression and finally the first slot. The table also records the first candidate independently, validation errors and the rejected response text where available. `NA` denotes an unavailable field.

**FailedAttempts** appears when the run folders contain `failed-*.json` events. Each event gives the first case, batch size, time and reason for an API, transport or wrapper failure. A failed batch is one event. Retrying it adds no extra scored inputs. Retain these files alongside the journal.

## Pair completed word-list runs

Use at least two distinct analyzers on the same input file. Each completed `--surface` run must use `lines` and have the per-occurrence evidence introduced in this revision.

```sh
mvn compile exec:java "-Dexec.args=--surface-tables runs/verb-report runs/verbs-dilbaz runs/verbs-zemberek"
```

**SurfacePairs** reports both covered, left only, right only and neither for each pair. These four counts partition all nonblank input occurrences. **SurfaceExamples** takes the earliest occurrence of each observed combination per pair and includes every analyzer for the selected occurrences. The reader checks the input hash, batch checksums, offsets, exact token sequence, number of rows and recomputed coverage. Different batch boundaries are allowed. Repeated spellings keep distinct occurrence IDs.

Saving all ordered word-list candidates adds disk use and checkpoint time. The analyzer timer excludes report and checkpoint writes. The `types` and `whitespace` modes keep compact batch statistics. Older aggregate logs cannot reconstruct ordered candidates. Preserve old runs and their original source revisions for resumption. Use fresh directories when changing the runner version.

## Offline regression checks

```sh
mvn "-Dtest=*Test,PromptScaleCheck" test
```

The scale check uses synthetic records for 21 configurations over 28,900 inputs. It tests reporting capacity without measuring inference latency or model quality.
