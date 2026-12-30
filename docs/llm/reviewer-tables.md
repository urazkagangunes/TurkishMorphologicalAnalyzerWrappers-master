# Resumable experiments and paper tables

The benchmark has 28,900 physical inputs. Use the same version of [cases3.xlsx](../../Resources/Tests/cases3.xlsx) for each system. The [scoring guide](scoring.md) specifies the original oracle, references and additional measures. The [LLM guide](README.md) specifies prompt selection, model tags and decoding.

## What can be reproduced without starting an experiment?

Run from the repository root with JDK 17, Maven 3.9 and Python 3.9 or later. Use a fresh destination for each offline export. Record the checked-out Git commit with the paper. The following commands do not request LLM predictions or run a benchmark.

```sh
git rev-parse HEAD
mvn test
python docs/llm/archive_tables.py target/archive-check
python docs/llm/wordlist_origin.py target/wordlist-review
```

Both Python scripts use only the standard library. The first checks membership against the workbook and verifies duplicate zero-shot batch rows before merging. The second reproduces the Section 4.3 inventory and the proposed Table 8 from archived spellings, source metadata and logs.

| Paper item | Source and reproducible output | Interpretation |
| --- | --- | --- |
| Table 4 | [14 examples](archive/table4.tsv) from the workbook and [full-2026.xlsx](../../Resources/Tests/full-2026.xlsx) | The first saved Dilbaz expression illustrates the row. The predicate defines acceptance. |
| Table 5 | [Six systems](archive/table5.tsv) from the stored pass flags in that workbook | Historical category rates, micro and macro means for the full and non-name groups |
| ITU comparison | [Identical 3,870 cases](archive/itu-matched.tsv) from the restricted ITU workbook and the matching rows of the six systems | Excludes both IS_OA and IS_SD. An ITU ranking over 28,900 inputs cannot be derived from this subset. |
| Table 7 | [Three historical Llama conditions](archive/table7.tsv) and [14 omitted IDs](archive/omitted.tsv) | Expression presence on the same 28,886 archived cases per condition. No responses are imputed. |
| Table 8 | [Source audit and draft](wordlist-origin.md) and [historical log counts](archive/wordlist/logs.tsv) | Counts distinct logged forms over distinct February input spellings. Old logs differ in duplicate handling and can include operational errors. |
| Table 9 | The local corpus summary contains only a header. The unparsed log alone cannot establish completed runs or denominators. | Runtimes and final counts remain unavailable for those runs. New completed surface runs produce both counts and rates. |

The [benchmark provenance study](benchmark-origin.md) distinguishes the archived files, author reports and available software evidence. Replaying the old SakOffline adapter's last-candidate behavior reproduces every archived display and decision. Eleven input spellings lack a source record. The revised adapter preserves the entire sequence and reads the last record even without a trailing blank line. Keep its future results separate from the historical column.

### Interpretation of the archived comparison

| Historical expression coverage | All 28,886, micro | 14 groups, macro | IS_OA only, 19,059 | Other 9,827, micro | 13 other groups, macro |
| --- | ---: | ---: | ---: | ---: | ---: |
| Zero-shot | 68.17% | 90.36% | 53.67% | 96.29% | 93.18% |
| One-shot | 56.90% | 92.11% | 36.31% | 96.83% | 96.40% |
| Few-shot | 82.54% | 97.50% | 73.74% | 99.61% | 99.32% |

One-shot produces 3,308 fewer expressions than zero-shot on proper names and 53 more on the remaining inputs. This reverses their order when proper names are removed. Of the 4,152 additional expressions for few-shot relative to zero-shot, 3,825 occur on proper names. These counts measure output availability for the historical prompts. They cannot establish general prompt stability or the correctness of all morphological tags. The historical F_GUDO rate is based on one case and has the same weight as any other category in the macro mean.

The historical analyzer ordering is also sensitive to this choice. TRMorph passes 18,283 cases and SakOffline passes 18,123 on the full workbook. Outside IS_OA, SakOffline passes 5,477 and TRMorph passes 3,278 of 9,840. MorTur has zero recorded passes for 19,060 proper names, while 1,283 of its 1,657 passes occur in F_GUD. Its pooled rate therefore changes from 5.73% to 16.84% when names are removed. These counts localize the differences. The archived first expression alone cannot distinguish a missing lexical entry from a mismatch in root extraction or a launcher failure.

The current word lists contain 686,649 nonblank verb rows (516,166 distinct strings) and 7,376 nonblank noun–adjective rows (4,500 distinct strings). Each nonblank row counts once in new surface runs. The [original log audit](archive/table8-log-audit.tsv) uses the current distinct spellings. The [February comparison](archive/wordlist/logs.tsv) uses the 516,163 verb spellings that predate the three later additions and the same 4,500 spellings on the second list. Neither comparison establishes out-of-vocabulary status.

## Run and resume when an experiment has been authorized

**The following examples start actual experiments.** No-argument launches of `MainExcelLlamaParseOnly` and `MainExcel` print usage. The old `MainExcel --legacy-excel` example and older console programs bypass the journal. Use the commands below for resumable paper runs.

```sh
mvn compile exec:java "-Dexec.args=--suite runs/comparison-a dilbaz zemberek llama/ZERO qwen/ONE_A aya/FEW_A"
```

This example selects five conditions. Each entry runs on the same complete workbook. The chosen order is saved in `plan.json`. Each selected system produces a directory with its own tables. The suite automatically builds `comparison/tables.xlsx` and the corresponding TSV files after every selected system has finished. To continue after shutdown, open the project and repeat the identical command with the same folder. Completed systems are replayed locally. No operating-system startup service is installed.

For a different suite, use a new root. Select each desired combination explicitly with `llama`, `qwen` or `aya` followed by a slash and one of `ZERO`, `ONE_A`, `ONE_B`, `ONE_C`, `FEW_A`, `FEW_B`, `FEW_C`. The [fixed LLM design](llm-evaluation.md) specifies all 21 combinations and 606,900 initial requests. Its [offline commands](llm-evaluation.md#offline-commands) export the plan or rebuild the results from completed logs.

The same execution path supports single-system commands.

```sh
mvn compile exec:java "-Dexec.args=--run qwen ONE_B runs/qwen-one-b"
mvn compile exec:java "-Dexec.args=--analyzer dilbaz runs/dilbaz"
```

Local analyzer aliases are `dilbaz` and `zemberek`. The `sak` alias takes a compatible offline analysis file. For `trmorph` use the installed `.fst` file, for `google` use `scripts/google_morph_checked.py` and for `mortur` select the installed launcher. Pass the path as the final argument or as `alias=path` in a suite. See [analyzer output checks](analyzer-evidence.md) for installation assumptions, legacy launchers, Sak source coverage and failure handling. The `itu` alias calls the external service on every selected input. A full run would contact it for all 28,900 cases. The restricted historical table above uses only cached results.

The [live SakMP worker](sakmp.md) uses `sakmp` with the path to `turkish.fst`. Its installation and ten-input compatibility check are separate from the full commands. The `sak` alias retains its offline behavior.

### Checkpoint rules

* Keep the whole run directory outside `target`. The `runs/` tree is ignored by Git. Export selected research artifacts separately after checking distribution rights. Local paths in `plan.json` may need redaction.
* A file lock prevents concurrent writers to the same log. Each benchmark record stores a case ID, token, checksum and either the original LLM prediction or every analyzer candidate in order. The log is forced to disk after each record. A complete newline ends a committed record.
* At restart the runner checks settings, source and input hashes, model digest or available resource fingerprint, and the saved ID/token sequence. It refuses inconsistent committed rows. An unterminated tail is preserved as an `interrupted-*.part` file and only that tail is removed from the journal. An in-flight request or the unsaved portion of a batch can run again.
* Abstentions, malformed replies and truncated generations are completed outcomes. They remain in the unconditional denominator. A transport, API or analyzer failure writes a separate `failed-*.json` file and stops the run. Repeating the command retries the unfinished work. No complete table is published for a partial sequence.
* A benchmark analyzer call uses up to 256 inputs, or one for ITU. Only the legacy unordered Google launcher needs a split before a repeated spelling. Every physical input counts separately.

## Report files and offline comparison

To compare independently completed benchmark directories, the following command validates the saved predictions and creates a fresh comparison without invoking any model or analyzer.

```sh
mvn compile exec:java "-Dexec.args=--tables runs/replay-a runs/dilbaz runs/qwen-one-b"
```

| Excel sheet and corresponding lowercase TSV | Contents |
| --- | --- |
| Versions | Git revision, source and input hashes, Java, installed library or launcher identifiers when available, Ollama version, model digest and prompt condition |
| Examples | The same selected physical ID in each of 14 categories, token, reference, predicate, first expression, extracted root, normalized root, candidate count and decisions |
| Metrics | Per-category counts and percentages, pooled totals and totals excluding IS_OA |
| Averages | Numerators, denominators, micro and macro percentages, and numbers of contributing and available groups for each measure |
| ProperNames | Coverage and original benchmark pass on all cases, only IS_OA and all other groups |
| Candidates | Unparsed counts and percentages among available records, source gaps, available counts, candidate totals, mean candidates per input and covered input, multiple-candidate counts and rates |
| Format | LLM diagnostic counts including abstentions, malformed JSON, rejected schema, rejected expressions and truncation, plus completion and conditional rates |
| LlmOutputs | Valid and invalid responses, accepted analyses and abstentions by model, condition and scope |
| LlmBenchmark | Pass rates over all inputs, valid responses and accepted analyses with [explicit denominators](llm-evaluation.md#reading-the-results) |
| LlmRoots | Normalized bare-form recovery over eligible reference cases, including rates conditional on valid responses and accepted analyses |
| ModelPairs | [Matched comparisons](llm-evaluation.md#paired-model-comparisons) between models under the same prompt, including joint outcomes and percentage-point differences |
| Rankings | Comparison of at least two systems for coverage, benchmark pass and first/any bare-form recovery. Ties share a rank at the displayed precision. |
| PromptSets, Sensitivity, PromptMacro | Completeness and fixed-shot A/B/C statistics by case and category weighting |
| PairedChanges, NameEffect, PromptCases | Gains and losses on matched IDs, contribution of proper names, and case-level outcomes for every available condition |
| ErrorSummary, MatchedCases | Counts by observable outcome, matched decisions, candidate positions and validation details. The complete case ledger is in `casediagnostics.tsv` only. |
| FailedAttempts | One event per failed request or analyzer batch, when such events were logged. These are separate from scored predictions. |

The [diagnostic guide](diagnostics.md) defines every outcome and the selection of examples.
The [archived discussion](error-analysis.md) links claims about Tables 5, 7 and 8 to the saved evidence.

See [sensitivity to demonstration selection](prompt-sensitivity.md) for the exact contrasts,
conditions needed for each sheet and the offline command for an existing seven-condition suite.

Micro percentages use summed hits divided by summed eligible cases. Macro percentages give each category with a nonzero denominator equal weight, using unrounded category rates. The primary reference-based rates use 11 categories. No reference is available for IS_OA, IS_BILES or IS_CA. Conditional measures can have fewer contributing categories. Missing denominators are marked `NA`. The first candidate is the first returned entry. Multiple candidates measure ambiguity or output volume and cannot independently establish overgeneration.

## Surface-form and runtime tables

The following commands start **separate analyzer experiments** on word lists or corpora. The same command and directory resume a stopped job.

```sh
mvn compile exec:java "-Dexec.args=--surface dilbaz lines Datas/F_VERB runs/verbs-dilbaz"
mvn compile exec:java "-Dexec.args=--surface zemberek types Datas/cosmos_tokens_freq_ge_5.csv runs/cosmos-zemberek"
```

Use `lines` for one form per nonblank line, `types` for a one-column token file with the required initial `token` header, and `whitespace` for whitespace-delimited corpus text. Read UTF-8, remove a leading byte-order mark, trim lines and preserve casing, punctuation, apostrophes, diacritics and repetitions. The runner performs no frequency weighting, lowercasing, Unicode normalization or deduplication. Pre-filtered type inputs cannot supply token-weighted rates without original frequencies.

`coverage.tsv` reports processed rows or occurrences, covered and unparsed counts and percentages. `runtime.tsv` adds candidate and batch counts, elapsed analyzer-call seconds and inputs per second. The journal stores 64-bit counts, batch input fingerprints, one-based unparsed input positions and elapsed nanoseconds. One unfinished batch may be repeated. Counts include each completed batch exactly once.

The `analyzer-status.tsv` file separates covered inputs, empty results and explicit unknown markers. For `lines`, the journal also stores each input and all returned candidates in order.
This adds disk space and checkpoint time. Use [the offline word-list comparison](diagnostics.md#pair-completed-word-list-runs)
to produce SurfacePairs and SurfaceExamples for completed runs. The `types` and
`whitespace` modes retain compact batch records.

Timing covers the wrapper call and its result alignment checks, including any wrapper-internal I/O. It excludes startup, source reading, checkpoint writes, report writing and downtime. Restarts may change cache state. Report resumed timings separately from uninterrupted measurements and record hardware, external versions, cache configuration and repetitions before making runtime claims. No missing historical time or unparsed count is inferred from another column.
