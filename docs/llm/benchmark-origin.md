# Benchmark provenance and dictionary overlap

[Case register](archive/origin/cases.tsv) · [2019 and 2026 counts](archive/origin/table15-crosswalk.tsv) · [Paired changes](archive/origin/paired.tsv) · [Shared roots](archive/origin/shared.tsv) · [Reproduction](#reproduction)

## Draft for the manuscript

### Methods for Table 4

We reused the 28,900 functional test cases and the available bare-form references associated with [Yıldız, Avar and Ercan (2019, §5.1, Table 15)](https://aclanthology.org/R19-1156.pdf#page=8). The authors selected lexical entries by attribute, generated forms with their finite-state transducer, analysed them with the same system and manually corrected some generated forms. We matched the category, position and complete input label of every row in the archived result workbooks. We retained all rows, including repeated spellings. The 28,900 rows represent 28,850 distinct surface strings. Eleven categories contain 8,239 pairs with 8,169 distinct reference forms. The other three contain only surface forms. The [benchmark predicate](scoring.md#cases-and-reference-forms) checks for a returned analysis in those three categories and for an accepted root in the paired categories. The workbook supplies no independent gold analyses for part of speech, suffixes or derivational structure.

The distribution reflects the inventories and form choices of the original test suite. For example, the [September 2018 dictionary](https://github.com/StarlangSoftware/Dictionary/blob/996038d907f9b309e320d7a8d6a0d3cca61167f7/src/main/resources/turkish_dictionary.txt) has two distinct entries marked `F_GUDO` and 1,367 marked `F_GUD`, matching the two group sizes. In contrast, five `IS_UUU` reference forms each appear twice. The 19,060 proper names (`IS_OA`) and 5,970 `IS_SD` cases together account for 86.61% of the rows. The pooled rate describes compatibility with this particular suite. We report each category separately, alongside macro-averages and results with proper names excluded.

### Results and interpretation for Table 5

The authors reprocessed TRMorph and SakOffline in 2026. Both systems retained the same pass decision on every case as in the archived 2019 workbook. TRMorph's displayed analysis changed in 1,816 rows, with the same candidate count in each. SakOffline used stored candidate lists. Its historical wrapper retained the last candidate in the first array slot, and a replay of that behavior reproduced every saved expression and pass decision. Eleven benchmark spellings had no entry in the offline file. We retain those failures in the historical denominator and identify them separately.

The benchmark's lexical origin matters for interpretation. On the 8,239 cases with supplied references, the archived 2026 pass rates were 89.11% for Dilbaz and 55.47% for Zemberek. Restricting the comparison to the 4,705 cases whose reference occurred in both available dictionaries changed the ordering to 90.63% and 93.28%, respectively. The change was concentrated in `IS_SD`. On its 2,709 shared cases, Zemberek passed 173 more cases than Dilbaz. On the other 1,996 shared cases combined, Dilbaz passed 48 more. A comparison on shared entries changes which cases contribute to the score and leaves other differences, including lexical attributes and candidate extraction, uncontrolled. These results show sensitivity to lexical selection. They cannot establish a causal effect or general linguistic accuracy.

### Contribution and limits

This study extends an existing functional evaluation. The new evidence includes comparisons with additional systems and prompts, a case-level reconciliation of earlier results, an audit of missing inputs and wrapper behavior, and a paired analysis of lexical overlap. The original authors' manual corrections do not supply an independent linguistic validation sample. We identified no independent annotations or recoverable case-level record of those corrections. A separate evaluation on independently sourced, annotated forms would be necessary to estimate generalization beyond the suite.

## Evidence for the input history

[The 2019 article](https://aclanthology.org/R19-1156/) describes the source lexicon as about 54,000 bare forms including 19,000 proper names. Its [functional tests](https://aclanthology.org/R19-1156.pdf#page=8) include the pairs preserved at `IS_UU:269` (*saat*, *saatler*) and `IS_BI_SI:79` (*geceyarısı*, *geceyarıları*). For the latter, the repository also accepts *geceyarı*. For `IS_OA`, the article mentions the given name, whereas the implemented predicate only requires a nonempty parse array. We make no inference about a candidate's proper-name tag from that flag.

The [case register](archive/origin/cases.tsv) labels a case by sheet and one-based physical row in the headerless [cases3.xlsx](../../Resources/Tests/cases3.xlsx). Its Git blob is `2878ff38e1e4cc3d57f43d559bf2f3305c783e92`. Result sheets have a header, so their row number must be the input row plus one. The audit checks every label after trimming the cell edges, including both members of every pair. The 2018 and 2019 workbook labels match all 28,900 inputs of the six-system 2026 workbook. This supports reuse of the case list and the available references. No exact release hash for the generator or the workbook used by the original authors was available.

The [inventory](archive/origin/inventory.tsv) and [row differences](archive/origin/case-history.tsv) show how the earlier `cases1.xlsx` and the evaluated workbook differ. A physical ID in the difference file refers to its respective workbook.

- Of 29,263 earlier rows, 27,706 have identical category, surface string and reference status/value in the evaluated workbook. All 363 omitted `IS_SD` pairs have a reference that also occurs in the earlier compound group. The available files do not document the reason for removal.
- The 1,186 `IS_BILES` pairs became surface-only cases. Of these, 1,183 spellings stayed the same and three changed. Eight `IS_UD` forms changed with the same references, including *karını* to *karnı* for *karın*. These eleven new spellings are precisely the missing offline Sak keys.
- The inventory counts literal endings. All four verb groups end in *yor*, `IS_UU` and `IS_UUU` end in *lar/ler*, and `IS_BILES` and `IS_BI_SI` end in *ları/leri*. The `IS_ST`, `IS_SD`, `IS_UD` and `IS_KG` rows end in *ı/i/u/ü*. These observations cannot identify the exact suffix templates, ambiguous readings or grammaticality checks.
- The September snapshot postdates the workbook's August 2018 modification field. It provides a historical comparison point. All 8,239 reference keys carry the corresponding flag in that snapshot. The 19,060 proper-name surfaces match keys marked `IS_OA` among 19,066 such entries. Only 5,970 of 6,125 `IS_SD` keys occur as references in that category. The distribution therefore also reflects selection and repeated tests per entry.

## Which results were reused or reprocessed?

The [transcription of Table 15](ranlp2019-table15.tsv) records the published counts from [Yıldız et al. (2019, p. 1371)](https://aclanthology.org/R19-1156.pdf#page=8). The crosswalk uses Dilbaz for the authors' system, Zemberek for Zemb., TRMorph for TRMo., SakOffline for the stored SakMP results and ITUWeb for ITUWS. These are column correspondences. They imply no identity of binaries across years.

| System | Matched cases | Archived 2019 passes | 2026 passes | Gains | Losses | Changed display cells |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Dilbaz | 28,900 | 28,716 | 27,812 | 9 | 913 | 1,968 |
| Zemberek | 28,900 | 20,117 | 19,866 | 0 | 251 | 3,990 |
| TRMorph | 28,900 | 18,283 | 18,283 | 0 | 0 | 1,816 |
| SakOffline | 28,900 | 18,123 | 18,123 | 0 | 0 | 0 |
| ITUWeb, 12 categories only | 3,870 | 3,692 | 3,424 | 0 | 268 | 591 |

The [crosswalk](archive/origin/table15-crosswalk.tsv) retains all four sources separately. The [paired comparison](archive/origin/paired.tsv) uses `acl19-results-withoutituws.xlsx` and `full-2026.xlsx`, plus the respective ITU files. A gain means that a previously failing row passed. Display changes include changes to the expression, the reported candidate count or both. [Examples](archive/origin/examples.tsv) select the first instance in workbook order for each event and category within each system, prioritizing decision changes. A display is insufficient to reconstruct a complete candidate set.

**The five-case discrepancy.** The fourteen published Dilbaz counts sum to 28,711, matching `cases3-results-v1.xlsx`. The printed overall count of 28,716 matches `acl19-results-withoutituws.xlsx`. Four proper names (*Çamardı*, *Eryatağı*, *Gökkuşağı*, *Günçiçeği*) and *özbeki* changed from failure to pass between the two files. The [five IDs](archive/origin/early-changes.tsv) account for the entire difference. Their cause is undocumented. We preserve the printed total and the individual counts.

**Evidence for 2026 processing.** The authors confirm reprocessing TRMorph and SakOffline in 2026. The [standalone-file comparison](archive/origin/standalone.tsv) checks the separate exports against the 2026 results on exactly the available rows. The separate file named `dilbaz-trmoprh-2026.xlsx` covers only 3,870 of them. The 28,900 TRMorph figures come from the consolidated workbook. For example, the archived expression for *rabbi* (`IS_ST:23`) changed from `rab<N><acc>` to `rab<N><p3s>`. Both cells report eight parses and a pass. The surviving records cannot distinguish candidate reordering from changes in candidate content. File names alone do not date a run. The Dilbaz file labelled 2025 has a February 2026 creation field and matches its 2026 counterpart on all observed fields.

**SakOffline.** The [original adapter](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/blob/4dfdca0dadf437543e23fc4b59d07451c5c65816/src/main/java/Wrappers/Sak/SakOfflineWrapper.java) wrote each candidate into the same array slot. The audit checks all 29,270 source blocks against their token sequence and keeps the last block for a repeated spelling. Matching by exact surface string gives [20,511 nonempty records, 8,378 empty lists](archive/origin/sak-source.tsv) and [11 absent keys](archive/origin/sak-unavailable.tsv). Among 10,008 multi-candidate rows, 10,006 have different first and last expressions. Replaying the last expression with the original count reproduces all displays and decisions, including the 18,123 passes. This is offline reuse of stored Sak candidates. The [revised adapter](../../src/main/java/Wrappers/Sak/SakOfflineWrapper.java) preserves every candidate. Its results require separate evaluation.

**Other changes.** Of 251 Zemberek losses, 240 are in `IS_OA`, including *Abidinoğlu*, whose earlier display contained `Prop` and whose later cell is blank. Of 268 ITU losses, 252 are in `IS_UU`. For *abcler*, the earlier display starts with `abc+Guess` and the later one is `abcler+?`. These records identify the change in observed behavior. Service settings and lexicon revisions at execution time remain uncertain. Compare ITU only on the [same 3,870 cases](archive/itu-matched.tsv).

**Additions since the 2019 comparison.** The [archived 2026 counts](archive/table5.tsv) include GoogleAnalyzer (17,690) and MorTur (1,657), absent from the earlier table. The [separate MorTur replay](mortur-roots.md) raises that count to 1,881 on unchanged inputs. The [three historical Llama configurations](archive/table7.tsv) record expression availability on 28,886 rows each. Each omitted the [first row of every group](archive/omitted.tsv). Those omissions are unobserved outcomes. This audit leaves their status unchanged.

## How much does dictionary overlap matter?

The [shared-root table](archive/origin/shared.tsv) pairs the 2026 archived pass flags by input. We use the reference bare form for the eleven paired categories. For `IS_OA`, `IS_CA` and `IS_BILES`, we separately check only the input spelling in rows marked `_SURFACE`. Cases count once per row, including repeated references. The gap is Dilbaz minus Zemberek in percentage points.

| Reference membership | Cases | Dilbaz passes (%) | Zemberek passes (%) | Gap (pp) |
| --- | ---: | ---: | ---: | ---: |
| All referenced cases | 8,239 | 7,342 (89.11) | 4,570 (55.47) | +33.64 |
| Both dictionaries | 4,705 | 4,264 (90.63) | 4,389 (93.28) | −2.66 |
| Dilbaz only | 3,134 | 3,078 (98.21) | 49 (1.56) | +96.65 |
| Zemberek only | 138 | 0 (0.00) | 131 (94.93) | −94.93 |
| Neither | 262 | 0 (0.00) | 1 (0.38) | −0.38 |

The shared subset contains 4,636 distinct normalized references. A shared spelling does not guarantee a shared lexical sense or compatible POS. Conversely, productive derivation, guessing or an alternative lemma representation can yield a pass for an absent key. The asymmetry in exclusive entries is consistent with an advantage from benchmark construction. The remaining 20,661 surface-only cases cannot support this root comparison. In a separate spelling check, 12,848 names occur in both resources. On those cases the pass counts are 12,848 and 12,844. Among the 6,192 names found only in the Dilbaz resource, the counts are 6,192 and 1,545.

**Why some Dilbaz results changed.** Of the 913 losses, 824 have supplied references. The [dictionary comparison](archive/origin/retention.tsv) finds 399 of these losses at absent keys and 415 at present keys lacking the relevant flag. Only ten losses occur where the flag remains. For *abadı* (`IS_SD:4`), the 2019 display starts with `abat+NOUN`, while the 2026 cell is blank. The key *abat* occurs in both Starlang snapshots, with `IS_SD` only in the earlier one. This association suggests a concrete mechanism to investigate. The precise runtime dictionaries and any concurrent rule changes cannot be recovered from the workbooks.

## Reproduction

Use the repository root at the revision containing this report. The [audit code and frozen lookups](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/ae307238342d649358bb5838075ac551a33da54b) require no new predictions. With Python 3.9 or later and the standard library, choose an unused output directory.

```sh
python -B docs/llm/benchmark_origin.py target/origin-replay
```

The [script](benchmark_origin.py) verifies the workbook and lookup hashes, checks labels and row order, reconstructs SakOffline and writes 13 UTF-8 TSVs under the new directory. To compare all files to the [published results](archive/origin), allowing for Git line endings, use the following command.

```sh
git diff --no-index --ignore-cr-at-eol docs/llm/archive/origin target/origin-replay
```

A zero exit status indicates agreement. `NA` denotes an unavailable or inapplicable field. The [source manifest](archive/origin/sources.tsv) records SHA-256 hashes of binary workbooks and LF-normalized Sak text, plus the available workbook timestamps. The [initial repository snapshot](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/4dfdca0dadf437543e23fc4b59d07451c5c65816) includes the benchmark and historical results. The [MorTur additions](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/5334401de3c390af76866ee01e56253e6a574eba) and [consolidated workbook and Llama exports](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/440e11e0069533cf559ddf744b2a01fbd3b43ba1) appear in subsequent commits. Commit and document dates describe the artifacts. They provide no guarantee of execution dates or exact historical software builds.

### Rebuild dictionary membership

Use JDK 17 and Maven 3.9. The [dictionary reader](../../src/main/java/BenchmarkLexicons.java) verifies the resource hashes before lookup. It trims keys, applies Unicode NFC and Turkish lowercasing, and unions flags over repeated spellings. It maps the workbook's `IS_BI_SI` to `IS_B_SI` in the dictionary. Zemberek uses `DictionaryItem.normalizedLemma()` in its default root lexicon. No POS or feature equality is imposed. The snapshots used for this diagnostic are as follows.

| Resource | Revision | SHA-256 |
| --- | --- | --- |
| [Starlang dictionary](https://github.com/StarlangSoftware/Dictionary/blob/996038d907f9b309e320d7a8d6a0d3cca61167f7/src/main/resources/turkish_dictionary.txt) | `996038d` (2018) | `8b006a40598485c9c089aea6162cba0384e4021028cce95742952459b24dcac0` |
| `turkish_dictionary.txt` | `io.github.starlangsoftware:Dictionary:1.0.36` | `8953bca0893b8970f6f6d543177bb7ed604352a5c8f45dfef7c265e01719e84a` |
| `tr/lexicon.bin` | `zemberek-nlp:zemberek-morphology:0.17.1` | `33dd79134112f5ee3153b4bddb64c22e229444448835d486a94fa189985d0ef1` |

The [project configuration](../../pom.xml) declares AnnotatedSentence 1.0.76 and Zemberek morphology 0.17.1. These versions describe the available build. The archived spreadsheets lack complete runtime manifests for the evaluated binaries, lexicons and services.

Run the following PowerShell commands with unused output paths. The download retrieves the pinned historical dictionary. The current membership file comes from Maven resources. The second Python invocation also prints the number of distinct historical keys carrying each comparable dictionary flag and how many workbook rows match. For `IS_BILES` the workbook supplies only inflected spellings and there is no matching same-name flag.

```powershell
mvn compile exec:java "-Dexec.args=--benchmark-lexicons target/origin-lex"
Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/StarlangSoftware/Dictionary/996038d907f9b309e320d7a8d6a0d3cca61167f7/src/main/resources/turkish_dictionary.txt' -OutFile target/turkish_dictionary_20180912.txt
python -B docs/llm/benchmark_origin.py target/origin-fresh --early target/turkish_dictionary_20180912.txt --current target/origin-lex/membership.tsv
git diff --no-index --ignore-cr-at-eol docs/llm/archive/origin target/origin-fresh
mvn "-Dtest=BenchmarkLexiconsTest" test
```

The [regression test](../../src/test/java/BenchmarkLexiconsTest.java) checks the current lookup results against all 28,900 published rows. Neither audit command changes the benchmark or calls an analyzer or an LLM.
