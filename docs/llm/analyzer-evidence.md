# Analyzer output checks for new runs

The journaled benchmark and surface commands check the full returned batch before scoring its first item. A completed lookup can yield an analysis, an empty list or an explicit unknown marker. An incomplete response stops the batch. These checks establish output availability. They cannot establish linguistic correctness or explain a lexicon gap.

## What counts

New analyzer manifests carry `analyzer_evidence = 1`. Each benchmark and `lines` record stores `analyzer_status` and the ordered `parses`. The benchmark retains the native response in `raw` where the adapter supplies it. Word lists retain the native unknown marker alongside an empty array.

| Status | Evidence | Treatment |
| --- | --- | --- |
| ANALYSIS | At least one candidate with a nonblank expression | Covered. The [original pass rule](scoring.md) still applies. |
| EMPTY | Successful lookup with zero candidates, including a Sak header without candidates | Unparsed. The benchmark outcome is `NO_ANALYSIS`. |
| UNKNOWN | The service or transducer explicitly returned `+?` | Unparsed. The benchmark outcome is `EXPLICIT_UNKNOWN`. |
| SOURCE_MISSING | No exact key in the supplied SakOffline file | Unavailable. A benchmark row stays in the full denominator with zero credit. A surface run stops. |

For a new benchmark, `casediagnostics.tsv` identifies each decision and `ErrorSummary` counts the outcomes. In `Candidates`, `available = n − source_missing`, `unparsed = available − covered` and `unparsed_pct = 100 × unparsed / available`. A zero denominator gives `NA`. Full-input coverage, benchmark pass rates and mean candidates per input retain the original denominator. For LLMs the existing format and abstention rules still apply.

Completed surface jobs write `analyzer-status.tsv` alongside `coverage.tsv` and `runtime.tsv`. The three counts sum to the number of processed inputs. Here `unparsed = EMPTY + UNKNOWN`. The compact `types` and `whitespace` logs store one-based `unknown_ids` within `unparsed_ids`. The `lines` mode also retains individual records. [Paired word-list examples](diagnostics.md) include the status.

## Adapter checks

* **SakMP** uses the [original Linux parser](sakmp.md) for fresh analyses under the `sakmp` alias. Its ten-input check validates candidate order, weights and empty responses against the historical archive.

* **ITUWeb** requires a successful HTTP exchange, the output area and one matching echoed token. Both `abcler abcler+?` and `abcler +?` yield zero candidates. A marker mixed with candidates, a missing result or an unexpected page stops the call. The [historical display](archive/origin/examples.tsv) for `IS_UU:2` remains unchanged. Live service availability and page layout require a separate check before an authorized run.
* **TRMorph and MorTur** require one ordered block per input occurrence with the correct echo on each line. Repeated spellings remain separate. The reader recognizes Foma `word<TAB>+?` and HFST `word<TAB>word<TAB>+?`. Missing or extra blocks, bad fields and mixed markers stop the batch. The archived [60-input HFST probe](archive/mortur-probe/responses.json) contains 34 explicit unknowns and 26 inputs with candidates. The offline test checks every expression in order. It cannot classify all historical blanks.
* **GoogleAnalyzer** uses the [ordered Python launcher](../../scripts/google_morph_checked.py) to return one JSON array per occurrence. For example, `["göl",[]]` records a successful empty result. Uncaught engine errors fail the process. The older unordered launcher can omit empty results. A missing key from that launcher stops the job because the cause is ambiguous.
* **SakOffline** requires candidate tuples under each header. Duplicate keys must agree. In the supplied `Resources/Sak/Cases1-parsed.txt`, 11 of 28,900 [benchmark lookups lack keys](archive/origin/sak-unavailable.tsv), leaving 28,889 available. The same file contains only 13 of 516,166 distinct trimmed verb spellings (43 rows) and 2 of 4,500 noun–adjective spellings (2 rows), counting exact case-sensitive matches. These numbers measure key overlap only. A SakOffline surface run needs output records for its own input list.
* **All adapters**, including Dilbaz and Zemberek, must return matching input tokens and non-null candidate arrays. Null slots, blank expressions and residual unknown placeholders stop the batch. A candidate can lack an extracted root and remain eligible for the existing root diagnostics.

## Reproduction and recovery

Run these offline checks from the repository root. They use fixtures, stored responses and a simulated Python engine.

```sh
mvn -o "-Dtest=*Test,PromptScaleCheck" test
python -B src/test/python/test_google_morph_checked.py
```

The following examples **start real experiments**. Use fresh run directories, select installed resources and record the engine and lexicon versions. See the [suite and recovery guide](reviewer-tables.md).

```sh
mvn compile exec:java "-Dexec.args=--analyzer google runs/google-checked scripts/google_morph_checked.py"
mvn compile exec:java "-Dexec.args=--analyzer trmorph runs/tr-checked ../../TRmorph/trmorph.fst"
mvn compile exec:java "-Dexec.args=--analyzer sak runs/sak-checked Resources/Sak/Cases1-parsed.txt"
```

On Windows the Python launcher uses WSL Ubuntu, user `ubuntu_user`, and `/home/ubuntu_user/.pyenv/versions/3.9.19/bin/python` with `turkish_morphology`. On Linux it uses `python3`. The pool uses fork and at most eight workers. Direct TRMorph lookup uses `flookup` on the selected FST in WSL Ubuntu or on Linux. Private temporary files protect the existing outputs. The legacy TRMorph launcher still uses fixed scratch filenames and can overwrite them. Reserve a separate installation directory if using that launcher. The resource hash covers the selected script, FST or offline file.

A failed batch creates a `failed-*.json` event. The event records the first input, batch size, time and reason. Output errors carry `MALFORMED_OUTPUT`, `MISALIGNED_OUTPUT`, `MISSING_OUTPUT` or `MISSING_SOURCE`, plus the token and up to 1,000 characters of evidence when available. Other wrapper exceptions appear as `WRAPPER_ERROR` in `FailedAttempts`. A malformed Sak file can fail during setup before a journal exists.

Repeat the same command after a transient problem. The journal verifies saved inputs and resumes at the first uncommitted record. A change to code, input or resource requires a new run directory. Older logs remain available for offline comparison and show `LEGACY` where analyzer evidence was unavailable. Historical scores are preserved. Extra validation and evidence add CPU, disk and replay work. No additional LLM requests are introduced.
