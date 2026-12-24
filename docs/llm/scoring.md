# Shared evaluation of Turkish morphological analyzers and LLMs

[BenchmarkScore](../../src/main/java/Tests/BenchmarkScore.java) scores a case once from a system's returned candidates. [BenchmarkReport](../../src/main/java/Tests/BenchmarkReport.java) computes the same counts and percentages for the Excel `Metrics` sheet and the LLM `metrics.tsv` file. The input workbook and the original benchmark pass rule are preserved.

## Draft methods paragraph for the paper

We evaluate each system on the same 28,900 cases in 14 categories. We report coverage as the proportion of cases that yield at least one analysis. For the 8,239 cases with a reference bare form, we also report exact bare-form recovery after Unicode NFC normalization and Turkish lowercasing. We score the first returned candidate and, separately, any returned candidate. The first-candidate measure gives each system one opportunity to match the reference. The any-candidate measure describes the information available to a downstream disambiguator. Missing analyses count as misses in both measures. We additionally report recovery conditional on producing an analysis, with the number of covered cases shown for each system. We retain the original category-specific benchmark pass rate for comparability. We report pooled results with and without proper names and provide counts by category. These measures assess output availability and agreement with the supplied bare forms. The workbook provides no independent verification of complete analyses, part-of-speech tags or feature sequences.

## Cases and reference forms

The [benchmark provenance study](benchmark-origin.md) identifies the original
reference inventory and compares archived results on the same physical rows.
Its shared-root comparison uses historical pass flags, including the two-character
exception below. Recompute first- and any-candidate recovery from complete predictions.

The [MorTur root correction](mortur-roots.md) changes the wrapper's interpretation of lexical symbols. The historical and revised columns use identical candidate order, input casing and scoring rules. Existing prediction logs retain the roots recorded at capture time.

Use [cases3.xlsx](../../Resources/Tests/cases3.xlsx), SHA-256 `078219114218a55cafe091eba7d07c1d2b6dbb40ca1faa0ee884a2089c45dd30`. Each sheet is headerless. Count physical cases, including each sheet's first row. Keep repeated tokens as distinct cases. The ID combines the sheet and the one-based row, e.g. `IS_KG:1`.

| Categories | Cases | Token | Bare-form reference | Original pass rule |
| --- | ---: | --- | --- | --- |
| IS_OA, IS_BILES, IS_CA | 20,661 | A | Unavailable | Nonempty parse array |
| IS_UU, IS_UUU, IS_ST, IS_SD, F_SD, F_GUD, F_GUDO, IS_UD, F_UD, IS_KG | 8,038 | B | A | Any returned root equals A |
| IS_BI_SI | 201 | B | A | Any returned root equals A or A with the final two characters removed |

The original comparison uses the wrapper's root string and case-sensitive equality. It uses no extra reference columns. The two-character exception applies only to the original benchmark pass rule. A pooled benchmark pass rate mixes coverage and reference matching, so label it explicitly in paper tables.

## Reading the counts

Report each numerator and denominator alongside its percentage. All pooled percentages use sums of counts. `WITHOUT_IS_OA` excludes 19,060 proper-name cases, leaving 9,840 cases and the same 8,239 reference pairs. The full comparison includes all 14 categories. A report generated for a subset covers only its supplied rows.

| Measure | Numerator | Denominator | Output (%) |
| --- | --- | --- | --- |
| Coverage | `covered` | `n` | `coverage_pct` |
| Original benchmark pass | `benchmark_pass` | `n` | `benchmark_pct` |
| First-candidate bare-form recovery | `first_match` | `paired` | `first_pct` |
| Any-candidate bare-form recovery | `any_match` | `paired` | `any_pct` |
| First-candidate recovery given coverage | `first_match` | `paired_covered` | `first_given_coverage_pct` |
| Any-candidate recovery given coverage | `any_match` | `paired_covered` | `any_given_coverage_pct` |

* A candidate must have a nonblank root or expression to count for coverage. The original array-length rule is kept separately for compatibility with legacy adapters that return empty slots. A missing root cannot match a reference.
* The additional bare-form measures trim both strings, normalize to NFC and lowercase using `tr-TR`. They retain diacritics and require full equality. For example, an analysis of `çelengi` with root `çelengi` contributes to coverage but misses the reference `çelenk`.
* First means position zero in the returned order. No probability ranking is assumed. If the correct root occurs only later, only the any-candidate check matches. `multiple` counts cases with more than one usable candidate. An LLM supplies at most one candidate, so its two recovery measures coincide.
* In a complete run, abstentions, invalid output and truncation contribute zero matches and remain in the unconditional denominators. `NA` indicates a zero denominator. The conditional denominator can differ across systems. Always show unconditional recovery alongside the conditional rate.
* JSON and schema compliance are separate LLM diagnostics. The [status summary](summarize.py) never adds points to the shared measures. A service error interrupts the benchmark and prevents publication of a complete score.

## Reproduce the checks

From the repository root with JDK 17 and Maven 3.9, run the following offline checks after caching the dependencies. They make no model requests.

```sh
mvn test
python docs/llm/summarize.py docs/llm/smoke/llama docs/llm/smoke/qwen docs/llm/smoke/aya
```

[BenchmarkScoreTest](../../src/test/java/Tests/BenchmarkScoreTest.java) checks false matches, missing outputs, Turkish normalization, the original exception and Excel/TSV agreement. [BenchmarkReplayTest](../../src/test/java/BenchmarkReplayTest.java) exercises all 28,900 IDs with synthetic responses. Its numbers are test fixtures. [LlamaInputsTest](../../src/test/java/Tests/LlamaInputsTest.java) checks sheet sizes, row IDs, Excel keys, token selection and demonstration separation.

For a completed [benchmark run](README.md#inputs-and-scoring-boundaries), the runner generates [Excel and TSV tables](reviewer-tables.md) after committing the final prediction. The following command independently replays the saved raw responses into a fresh file without contacting Ollama. Substitute an existing run directory for `runs/qwen-one-b`. Use the matching scorer revision and retain the original manifest and predictions.

```sh
mvn compile exec:java "-Dexec.args=--score runs/qwen-one-b runs/qwen-one-b/replayed.tsv"
python docs/llm/summarize.py runs/qwen-one-b
```

Replay checks the workbook hash, mode, expected count, prompt settings, IDs, tokens and decoded predictions. It refuses to overwrite a report. Smoke directories cannot produce benchmark scores. For classical systems use the [resumable analyzer command](reviewer-tables.md). The optional legacy Excel export preserves its original pass counts in `Summary`. Its `Metrics` sheet uses the full candidate arrays before exporting the first expression to the case sheets.

## Historical replay check

[HistoricalScoringTest](../../src/test/java/Tests/HistoricalScoringTest.java) reads the six tracked `Resources/Tests/llama-parse-*.xlsx` workbooks. It checks the two systems on identical cases, merges identical repeated zero-shot batch records by category and case, and rejects conflicts. For both systems it reads the first expression and takes the text before the first plus sign as the candidate root. This proxy is necessary because those files lack the complete candidate arrays. They also lack the raw LLM envelopes. Only coverage and first-candidate measures can be checked this way.

| Historical output | Covered / 28,886 | First matches / 8,228 pairs | First matches / covered pairs |
| --- | ---: | ---: | ---: |
| Dilbaz | 27,886 (96.54%) | 5,737 (69.73%) | 5,737 / 7,419 (77.33%) |
| Llama zero-shot | 19,691 (68.17%) | 1,146 (13.93%) | 1,146 / 7,879 (14.54%) |
| Llama one-shot | 16,436 (56.90%) | 1,195 (14.52%) | 1,195 / 7,960 (15.01%) |
| Llama few-shot | 23,843 (82.54%) | 1,541 (18.73%) | 1,541 / 8,197 (18.80%) |

The historical files omit the first row of each sheet. This removes 14 cases, including 11 pairs. The historical prompts and output checks also differ from the [current protocol](README.md). Keep these regression checks separate from new experiments. No Qwen or Aya benchmark results are inferred from the smoke records.
