# Did MorTur process the benchmark?

The [separate 60-input live check](mortur-probe.md) examines capitalization and the extraction of roots from marked stems. The evidence below comes from the historical batches.

**Yes.** The 14 archived HFST batches dated 25 February 2026 contain one aligned response block for each of 28,900 benchmark inputs. Every one of the 23,874 blank MorTur cells corresponds to an explicit lookup response of the form `token<TAB>token<TAB>+?`. The remaining 5,026 cases have one or more candidate analyses. No response block was missing or unreadable. Each associated standard error file was empty.

| Scope | Inputs | Explicit `+?` | At least one candidate | Candidates but failed predicate | Passed |
| --- | ---: | ---: | ---: | ---: | ---: |
| All | 28,900 | 23,874 | 5,026 | 3,369 | 1,657 |
| IS_OA | 19,060 | 19,060 | 0 | 0 | 0 |
| Other 13 groups | 9,840 | 4,814 | 5,026 | 3,369 | 1,657 |
| IS_SD | 5,970 | 2,755 | 3,215 | 3,189 | 26 |
| F_GUD | 1,367 | 75 | 1,292 | 9 | 1,283 |

IS_SD and F_GUD are examples within the other 13 groups. See [all categories](archive/mortur/summary.tsv) and [all case IDs](archive/mortur/cases.tsv). The resulting 17.39% candidate coverage and 5.73% benchmark pass measure different outcomes. An explicit unknown response means the configured lookup returned no candidate for that spelling. The response alone cannot distinguish a missing entry, capitalization, an unsupported inflection or a build limitation.

## Evidence on capitalization

Every IS_OA token starts with an uppercase letter. We matched the Turkish lowercase of each name against unchanged inputs already present elsewhere in this same benchmark. There were [56 distinct spelling pairs](archive/mortur/casing.tsv), with candidates for 44 lowercase spellings and explicit unknowns for 12. Repeated lowercase spellings contribute once, using their first case in workbook order. The script checks that all repeats have the same candidate-presence status.

| Name ID and original input | Other case ID and input | First expression for the lowercase input |
| --- | --- | --- |
| IS_OA:3523 *Burcu* | IS_SD:916 *burcu* | `burcu<NOM><Num:Sg><Poss:No><Case:Nom>` |
| IS_OA:6120 *Esma* | IS_CA:120 *esma* | `esma<NOM><Num:Sg><Poss:No><Case:Nom>` |
| IS_OA:1707 *Aslı* | IS_UD:11 *aslı* | `as<NOM><With><NOM><Num:Sg><Poss:No><Case:Nom>` |
| IS_OA:9273 *Kadri* | IS_UD:82 *kadri* | `+?` |

The original uppercase inputs all received `+?`. The lowercase readings illustrate how a candidate can reflect a different lexical interpretation. This naturally occurring overlap is selective. It cannot estimate how many of the remaining names would receive a candidate after a casing change. We kept the inputs, scores and wrapper settings unchanged.

The [local source check](archive/mortur/lexicon.tsv) found one exact literal match to an original name in the root section of `words.lexc`. It was the single character `B` in the `AlphaNum` class. No multi-character name matched literally. Turkish lowercasing produced 3,970 literal matches. The check compares only the first whitespace-delimited field of a root entry. It does not expand special symbols, transducer rules or continuation classes. These counts measure textual overlap with a local source snapshot. They cannot establish the exact lexical coverage of the historical binary.

## Did the wrapper lose evidence?

The [historical driver](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/blob/5334401de3c390af76866ee01e56253e6a574eba/src/main/java/MainExcel.java) invoked MorTur once per category through the [wrapper](../../src/main/java/Wrappers/MorTur/MorTurWrapper.java). It passed input spellings unchanged, ignored unknown rows and grouped accepted expressions by spelling. In principle the adapter can also leave an empty array when a line is missing or unrecognized. We checked the archived files independently before applying any grouping.

1. Match the exact UTF-8 input file for each category, with LF separators and no trailing newline. Reject absent or ambiguous matches. [Batch names and SHA-256 digests](archive/mortur/batches.tsv) identify the files.
2. Split HFST output into blocks at blank lines. Require the correct number of blocks, the exact input token at each position and a recognized format for every row. The observed forms are an explicit three-field unknown or one or more two-field analyses. Reject missing, mixed or malformed responses.
3. Reconstruct the original first expression, pooled count and pass flag using [root extraction](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/blob/836dd0cc9df979ff9f1e030012e959d3e1f292c5/src/main/java/Wrappers/MorTur/MorTurSegmenter.java) as implemented at the time of the run and the [category predicates](scoring.md). Compare against both `dilbaz-mortur-deneme3-full-2026.xlsx` and `full-2026.xlsx`. All 28,900 rows agree in both workbooks.
4. Recompute the pass decision from each occurrence's own candidates. All decisions remain unchanged. The first expression and count in the spreadsheets cannot independently validate later candidate text, which is present in the archived HFST files.

One historical counting defect affected *uluyor*. At F_GUD:1224 and F_GUD:1225 the raw output contains four candidates per occurrence. Pooling by spelling made the workbook report eight for each. The references are *ula* and *ulâ*. The first case passes and the second fails under both counting methods. The raw candidate total is 22,601 across all inputs, while summing the workbook displays gives 22,609. The other within-group repeats, *ceddi* and *kadri*, received `+?` on both occurrences. The [current benchmark runner](../../src/main/java/BenchmarkRun.java) already separates repeated spellings into different MorTur calls.

## Reproduction and scope

Use Python 3 from the project root. The [audit script](audit_mortur.py) uses the standard library. Each command requires a fresh output path. No command performs inference, compiles a transducer or calls a morphological analyzer.

To recompute the summary and lowercase pairs from the published per-case evidence and the repository workbooks, run

```sh
python -B docs/llm/audit_mortur.py target/mortur-public --ledger docs/llm/archive/mortur/cases.tsv
```

To verify the original responses independently, supply the local folder with the matching input, output and stderr files. The optional lexicon argument adds the source check.

```sh
python -B docs/llm/audit_mortur.py target/mortur-raw --raw ../../MorTur
python -B docs/llm/audit_mortur.py target/mortur-source --raw ../../MorTur --lexicon /path/to/MorTur/words.lexc
```

The archived HFST batch files remain outside this repository. The ledger publishes the derived status, candidate counts and decision for every ID. The public command can check the counts and workbook agreement. The [ordered candidate expressions](archive/mortur/expressions.tsv) are now also available. The [offline rescoring command](mortur-roots.md) reconstructs the HFST response blocks and checks all batch digests without requiring a local installation. The historical pass counts on this page use the earlier root extractor.

The local launcher pipes UTF-8 inputs through `hfst-optimized-lookup` with `analyze.ol`. The inspected local installation reports HFST package `3.16.0-5build4` and [MorTur source revision f74b32c](https://github.com/berkeozenc/MorTur/tree/f74b32c07c30294a5ee78ef4d34112bd1641dd1d). Its tracked makefile adds dependency aliases. The local `analyze.ol` SHA-256 is `e935e5b9c63c021a22e5a3a7a2c41d4ed34b099c0cee84a285562bee5b5821de`. No contemporaneous binary digest was recorded in the workbooks. These installation details describe the machine at audit time. The findings apply to the archived benchmark only. They leave the separate word-list and corpus runs unverified.
