# Section 4.3. Surface-form parse coverage

[Input counts](archive/wordlist/inventory.tsv) · [Base assignments](archive/wordlist/bases.tsv) · [Depth](archive/wordlist/depth.tsv) · [Dictionary overlap](archive/wordlist/lexicons.tsv) · [Table 8 audit](archive/wordlist/logs.tsv) · [Reproduction](#reproduction)

## Draft for the paper

### Materials and measurement

We evaluated surface-form parse coverage on two lists, `F_VERB` and `IS_NOUN_ADJ`. Each source sheet pairs a spelling with a sequence of finite-state labels. The systematic expansion of a small set of bases across many paths is consistent with generation by rules. We could verify the export and the path structure. The identity of the original generator, its settings and the criteria for choosing the bases remain undocumented. The workbook contains no corpus locations or occurrence frequencies. We therefore make no claim about natural attestation, grammaticality or novelty to an analyzer.

We retained the order, case, punctuation and repetitions of the exported entries. The archival comparison uses the 686,646 verb rows and 7,376 rows in the second list that have state sequences, corresponding to 516,163 and 4,500 distinct spellings. The previously reported values of 686,650 and 7,377 coincide with the worksheet sizes including their headers. The last three verb entries lack state sequences and were added after the archived result files entered the repository. We report them separately. We count each spelling once in the historical comparison. For a system with complete records, coverage is the fraction of input spellings for which at least one analysis was returned. We report negative-log frequencies separately where only failures were retained.

### Results and limitations

The large number of forms masks a small number of lexical families. Matching the initial state and the beginning of each spelling yielded 24 inferred verb bases and 12 inferred bases in the second list. Two families, *ev* and *Ahmet*, account for 7,241 of its 7,376 rows (98.17%). The second list also includes pronouns and a question particle. The list names describe the input collections and impose no part-of-speech requirement on an analysis.

All 36 inferred bases occur as spelling keys in the available Dilbaz and Zemberek dictionaries. Even so, their verb logs differ substantially. Dilbaz records zero analyses for 16 of 516,163 spellings, while 285,249 spellings appear in the Zemberek negative log. The presence of a base string alone cannot establish support for a particular stem class, suffix combination or analysis. The archived implementation could also record runtime exceptions as failures. The comparison therefore measures behavior on a narrow set of form families. It does not establish generalization to unseen roots, recovery of the intended segmentation or accuracy on naturally occurring text.

### Proposed Table 8 caption

**Surface-form coverage evidence by distinct spelling.** Each cell reports the count and percentage of distinct spellings in the selected negative log. The denominators are 516,163 verb forms and 4,500 forms in the second list. Repeated spellings contribute once. A log entry can reflect an empty result or a processing failure. Only the saved Dilbaz output allows an independent comparison of every spelling with its recorded candidate count.

| Archived system | Verb log, n / 516,163 (%) | Noun–adjective log, n / 4,500 (%) |
| --- | ---: | ---: |
| Dilbaz | 16 (0.0031) | 1 (0.0222) |
| Zemberek | 285,249 (55.2634) | 619 (13.7556) |
| TRMorph | 139,852 (27.0945) | 674 (14.9778) |
| SakOffline | 277,675 (53.7960) | 354 (7.8667) |
| GoogleAnalyzer | 76,097 (14.7428) | 1,374 (30.5333) |
| MorTur | 224,266 (43.4487) | 2,049 (45.5333) |

The [machine-readable table](archive/wordlist/logs.tsv) preserves the log paths, raw counts and denominators. Absence from a negative log alone cannot verify a successful parse. For Dilbaz the complete archived counts yield coverage of 516,147/516,163 and 4,499/4,500. See [worked examples](error-analysis.md#table-8-which-word-forms-separate-the-analyzers) for the saved analyses.

## Source audit

The local workbook `MorfolojikAnaliz.xlsx` has SHA-256 `9a3a58534620d8341b495ae488aa511d0627eed11c1c1edfd9b677f8856d1d8f`. The [exporter](../../src/main/java/Tools/ExcelToTxtExporter.java) reads column A from *Fiil* and *İsim-Sıfat*, skips the header, trims cell edges and drops empty values. Every subsequent cell in A is populated. The two current lists agree with the workbook in every position. The remaining columns in these sheets record up to twelve and seven states respectively. No lexical root, transition label or gold analysis column is supplied. The separate notes sheet is outside the export.

| Count | F_VERB | IS_NOUN_ADJ |
| --- | ---: | ---: |
| Physical sheet rows with header | 686,650 | 7,377 |
| Current nonblank input lines | 686,649 | 7,376 |
| Distinct current spellings | 516,166 | 4,500 |
| Rows with a state sequence | 686,646 | 7,376 |
| Distinct spellings on these rows | 516,163 | 4,500 |
| Occurrences beyond the first per spelling | 170,483 | 2,876 |
| Spellings occurring at least twice | 118,654 | 1,654 |
| Distinct state sequences | 46,334 | 175 |
| Distinct spelling and sequence pairs | 685,510 | 7,210 |

The [February snapshot](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/5334401de3c390af76866ee01e56253e6a574eba) contains blobs `36c3c06d7272d3eb89223b46b5a8f72c0dee7ebf` and `b7409181ec017a17206d3a832cf2196b0a733765`. The [April change](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/440e11e0069533cf559ddf744b2a01fbd3b43ba1) appends [three strings](archive/wordlist/unlinked.tsv) to the verb list. Their purpose is undocumented. None occurs in the selected negative logs or in the saved Dilbaz output. The current [verb](../../Datas/F_VERB) and [second](../../Datas/IS_NOUN_ADJ) lists remain unchanged. New line-based runs retain every nonblank line. The [earlier audit](archive/table8-log-audit.tsv) uses the current list sizes, including those extra three verb types.

The two archived Dilbaz files contain one record for every distinct February spelling in order of first occurrence. The 16 empty verb records correspond to 21 input lines, and the single empty record in the other list corresponds to one line. This mapping does not imply independent predictions on repeated rows. The [frequency table](archive/wordlist/frequency.tsv) preserves the multiplicities. For instance, the two *den* rows on verb lines 50 and 51 use different final states, `PassiveHn` and `PassiveN`. Lines 30,010 and 30,011 have identical spellings (*hazırlanamayacak*) and state sequences. Both types of repetition occur.

The [historical console](../../src/main/java/MainConsole2026Updated.java) deduplicates negative entries by wrapper and spelling and catches runtime exceptions. Other logs retain some repetitions. For example, the selected GoogleAnalyzer verb file contains 95,006 records covering 76,097 spellings. The common denominator in the proposed table is the number of distinct spellings in the February input. It is possible to reconstruct log membership on that set without knowing which input file every historical process opened.

## Inferring bases and quantifying depth

We inspected the shortest paths for each initial state and the shared prefixes of longer forms. The [published mapping](wordlist-bases.tsv) assigns a base only if the initial state and exactly one prefix rule match. Variants such as *anlıy-* for *anla* and *diy-* for *de* cover observed spellings. States distinguish *ak* from *aksa*. Conversely, `VerbalRoot(F5PL)` includes both *dal-* and *kal-* strings, and `PronounRoot(PERS)` includes *ben-* and *biz-*. This gives 23 and 11 starting states, respectively, for the 24 and 12 inferred bases. There is no claim that these inferred assignments recover the original seeds exactly. For example, the 1,617 *kal-* rows carry `F5PL`, whereas the available Dilbaz resource marks *kal* with `F5PL-NO-REF`.

The [depth distribution](archive/wordlist/depth.tsv) counts transitions as the number of contiguous nonempty states minus one. These counts are exact for the worksheet. Verb paths range from 1 to 11 transitions, with 181,312 of 686,646 rows at the mode of 8. Paths in the other list range from 1 to 6, with 3,312 of 7,376 rows at the mode of 5. A spelling can occur at multiple depths. The distinct counts across depths therefore need not sum to the total.

**Why the exact suffix counts remain uncertain.** Both *kop* and *kopar* have one transition in the first verb block. In the available Starlang `MorphologicalAnalysis:1.0.69` state machine, the first path uses the zero label and the second uses `Ar`. The first two entries on the second sheet, *mi* and *miyim*, even share a state pair that allows both zero and nonzero labels. For each adjacent state pair we checked the labels in `turkish_finite_state_machine.xml` (SHA-256 `b96a011c456ff74bf6e0ba28c9a83e48b743ba5832bf471031ac4200b00539ea`). The [label table](archive/wordlist/labels.tsv) sums the minimum and maximum contributions of each edge, using zero for `0` and one for any other label. It ignores phonological restrictions and does not assume that every permitted label produces the observed spelling. A label can itself encode several features.

The interval collapses to one count for 4,249 verb rows and 77 other rows. At least one state pair has no literal match in this comparison resource for 584 and 738 rows respectively, shown as `NA`. The remaining paths permit multiple counts. The worksheet lacks the chosen transitions and the generating machine's revision. Exact overt suffix counts would require further source evidence.

## Dictionary evidence

[Per-base results](archive/wordlist/bases.tsv) show the first input line, an example, row counts and source matches. [Summary](archive/wordlist/lexicons.tsv) counts each inferred base once. Lookup uses trimmed, NFC-normalized keys with Turkish lowercasing. A hit requires only a spelling match, regardless of POS. A miss can reflect lexical notation, productive derivation, source selection or spelling differences.

| Available resource | Verb keys / 24 | Other keys / 12 | Lookup |
| --- | ---: | ---: | --- |
| Dilbaz | 24 | 12 | Starlang Dictionary 1.0.36, first field |
| Zemberek | 24 | 12 | Zemberek morphology 0.17.1, default normalized lemma |
| [TRMorph](https://github.com/coltekin/TRmorph/tree/fbceb1133fbdc51bd63693d448b7cb75672e2256/lexicon) | 22 | 11 | First literal field in the 14 lexicon files listed in the manifest |
| [GoogleAnalyzer](https://github.com/google-research/turkish-morphology/tree/83d4b967dc09ff947d15a4b20a81dd328c2c4f81/src/analyzer/lexicon/base) | 19 | 11 | Root field of base TSVs |
| [MorTur](https://github.com/berkeozenc/MorTur/blob/f74b32c07c30294a5ee78ef4d34112bd1641dd1d/words.lexc) | 24 | 10 | First literal field, retaining special symbols |
| SakOffline and ITUWeb | NA | NA | Underlying root dictionaries unavailable |

The [Java resource hashes](benchmark-origin.md#rebuild-dictionary-membership), [external file hashes](archive/wordlist-source/source-files.tsv) and [literal hit locations](archive/wordlist-source/source-keys.tsv) identify the inspected sources. Source membership alone cannot recover the dictionaries used by historical binaries. For example, MorTur has literal nominal entries for *de* and *ye*. These hits alone say nothing about verbal use. The ITU service has no Table 8 result here.

## Reproduction

Run the following at the repository root with Python 3.9 or later and a new output directory. No model or analyzer is needed. The [audit code](https://github.com/urazkagangunes/TurkishMorphologicalAnalyzerWrappers-master/commit/54e3d19bc322a8c78e2c310a66de74327d13c347) uses the original lists, outputs and logs plus the [numeric projections and lexical lookups](archive/wordlist-source). The [source manifest](archive/wordlist/sources.tsv) records SHA-256 after decompression and LF normalization.

```sh
python -B docs/llm/wordlist_origin.py target/wordlist-review
git diff --no-index --ignore-cr-at-eol docs/llm/archive/wordlist target/wordlist-review
python -B docs/llm/test_wordlist_origin.py -v
```

Each compressed file has one numeric row per input line, without a header. The fields are the one-based rule number after the mapping header, the first input line carrying that state sequence, transition count, lower label count and upper label count. Rule and path ID zero mark no path. A count of −1 means unavailable. Input line *i* corresponds to sheet row *i* + 1. These derived records allow independent aggregation. The original workbook is outside the repository and its redistribution terms are unknown. Checking every original state name against the numeric projection requires access to that workbook.

### Optional source verification

Use JDK 17, Maven 3.9, Python with openpyxl 3.1.5 for read-only source inspection, and fresh directories. The [projection script](wordlist_projection.py) verifies the workbook, matches both sheet headers and every spelling in order, and checks the local Maven resource. Replace the workbook argument with its location if needed. The [aggregator](wordlist_origin.py) verifies the uncompressed numeric rows, so compression metadata may differ.

```sh
mvn -o compile exec:java "-Dexec.args=--wordlist-lexicons target/wordlist-java"
git diff --no-index --ignore-cr-at-eol docs/llm/archive/wordlist-source/java-keys.tsv target/wordlist-java/java-keys.tsv
python -B docs/llm/wordlist_projection.py ../MorfolojikAnaliz.xlsx target/wordlist-paths
python -B docs/llm/wordlist_origin.py target/wordlist-from-source --projection target/wordlist-paths
git diff --no-index --ignore-cr-at-eol docs/llm/archive/wordlist target/wordlist-from-source
```

For the external dictionaries, supply local checkouts of the three linked revisions in the order below. The [lookup script](wordlist_lexicons.py) reads source text only. Replace the example paths with the respective checkout roots.

```sh
python -B docs/llm/wordlist_lexicons.py ../TRmorph ../turkish-morphology ../MorTur target/wordlist-external
git diff --no-index --ignore-cr-at-eol docs/llm/archive/wordlist-source/source-files.tsv target/wordlist-external/source-files.tsv
git diff --no-index --ignore-cr-at-eol docs/llm/archive/wordlist-source/source-keys.tsv target/wordlist-external/source-keys.tsv
```

A zero exit status from each comparison indicates agreement. No command above rewrites a source list, updates a score in an existing workbook or launches a new evaluation.
